package tk.vhhg.choredebt.service.debt

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.log.forLog
import tk.vhhg.choredebt.model.*
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.port.NoOpGroupDebtsChangedPort
import tk.vhhg.choredebt.port.NoOpPushDeliveryPort
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.PushDeliveryPort
import tk.vhhg.choredebt.service.PushFormatter
import tk.vhhg.choredebt.service.notifyGroupDebtsChanged
import tk.vhhg.choredebt.service.pushAfterCommit
import java.time.Instant
import kotlin.math.sign

/**
 * Application service that records directed obligations from one payer to each selected member.
 *
 * Persists [DebtOperation]s inside a single transaction id, classifying each as
 * [OperationType.DEBT] or [OperationType.RETURN] from the current pair balance.
 * When a payment crosses zero, a closing return and a new debt are both stored.
 * Live-update listeners and the counterparts' devices are notified only after a
 * successful commit.
 *
 */
@Service
class EachOweService(
    private val debtRepository: DebtRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupDebtsChangedPort = NoOpGroupDebtsChangedPort,
    private val push: PushDeliveryPort = NoOpPushDeliveryPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Record directed obligations from `personId` to each id in `obligors`.
     *
     * Each selected counterpart owes the actor `amount` (or the actor owes
     * them, when `amount` is negative). If the pair already has a balance
     * in the opposite direction, the new charge is a write-off ([OperationType.RETURN])
     * rather than an added debt. Skips the payer when they appear in `obligors`
     * and counts a repeated id once.
     * A zero `amount` returns an empty [Transaction] without persisting.
     * If any id is outside the actor's group nothing is stored. If any insert
     * fails, the whole transaction id is removed. Both cases return `null`.
     * `reason` is cut to [DebtRules.MAX_REASON_LENGTH] characters.
     *
     * @param personId person creating the debt.
     * @param obligors counterparts who should owe (or be owed, when `amount` is negative).
     * @param amount   signed amount in cents applied to each counterpart.
     * @param reason   free-text reason stored on every operation.
     *
     * @return created transaction, or `null` if the actor has no group, an obligor is not in it,
     *         or persistence rolled back.
     */
    @Transactional
    operator fun invoke(
        personId: PersonId,
        obligors: List<PersonId>,
        amount: Long,
        reason: String
    ): Transaction? {
        log.debug(AppMarkers.DEBT) {
            "each-owe person=${personId.value} obligors=${obligors.size} amount=$amount reason=${reason.forLog()}"
        }
        if (amount == 0L) {
            log.debug(AppMarkers.DEBT) { "each-owe skipped zero amount person=${personId.value}" }
            return Transaction(obligors.size, 0, 0, listOf())
        }
        val actor = personRepository[personId] ?: run {
            log.warn(AppMarkers.DEBT) { "each-owe no group person=${personId.value}" }
            return null
        }
        val groupId = actor.groupId
        LogContext.setGroup(groupId)
        val counterparts = obligors.distinct()
        val members = personRepository.getPeopleInGroup(groupId).map { it.id }.toSet()
        if (!members.containsAll(counterparts)) {
            log.warn(AppMarkers.DEBT) { "each-owe foreign obligors person=${personId.value}" }
            return null
        }
        debtRepository.lockBalances(groupId)
        val balances = collectBalances(personId, groupId)
        val storedReason = reason.take(DebtRules.MAX_REASON_LENGTH)
        val result = mutableListOf<DebtOperation>()
        val txId = debtRepository.getNextTransactionId(groupId)
        val now = Instant.now()
        for (obligorId in counterparts) {
            if (personId == obligorId) continue
            val minmax = minOf(personId, obligorId) to maxOf(personId, obligorId)
            val balance = balances[minmax.first.value to minmax.second.value] ?: 0L
            // Selected counterpart owes the actor; sign follows the ordered pair in storage.
            val signedAmount = storageAmount(personId, obligorId, amount)
            if (balance == 0L || balance.sign == signedAmount.sign) {
                result += debtRepository.addDebt(
                    minmax.first,
                    minmax.second,
                    signedAmount,
                    storedReason,
                    OperationType.DEBT,
                    txId,
                    groupId,
                    now,
                    createdBy = personId,
                ) ?: return rollback(txId, groupId)
                continue
            }
            val newBalance = balance + signedAmount
            if (newBalance == 0L || newBalance.sign == balance.sign) {
                result += debtRepository.addDebt(
                    minmax.first,
                    minmax.second,
                    signedAmount,
                    storedReason,
                    OperationType.RETURN,
                    txId,
                    groupId,
                    now,
                    createdBy = personId,
                ) ?: return rollback(txId, groupId)
                continue
            }
            result += debtRepository.addDebt(
                minmax.first,
                minmax.second,
                -balance,
                storedReason,
                OperationType.RETURN,
                txId,
                groupId,
                now,
                true,
                createdBy = personId,
            ) ?: return rollback(txId, groupId)
            result += debtRepository.addDebt(
                minmax.first,
                minmax.second,
                newBalance,
                storedReason,
                OperationType.DEBT,
                txId,
                groupId,
                now,
                createdBy = personId,
            ) ?: return rollback(txId, groupId)
        }
        if (result.isNotEmpty()) {
            notifyGroupDebtsChanged(liveUpdates, groupId)
            result.byCounterpart(personId).forEach { (counterpart, operations) ->
                pushAfterCommit(push, listOf(counterpart), PushFormatter.debt(actor, operations))
            }
        }
        log.info(AppMarkers.DEBT) {
            "each-owe stored person=${personId.value} tx=$txId ops=${result.size} amount=$amount"
        }
        return Transaction(counterparts.size, amount*counterparts.size, amount, result)
    }

    /**
     * Signed cents for “`counterpart` owes `actor` `amount`”.
     *
     * Storage keeps `person1.id < person2.id`. Positive means person2 owes
     * person1, so the sign flips when the actor is the higher id.
     *
     */
    private fun storageAmount(actor: PersonId, counterpart: PersonId, amount: Long): Long =
        if (actor < counterpart) amount else -amount

    private fun collectBalances(
        personId: PersonId,
        groupId: GroupId
    ): Map<Pair<Int, Int>, Long> =
        debtRepository.getGroupBalance(personId, groupId)
            .groupingBy { it.person1.id.value to it.person2.id.value }
            .fold(0L) { acc, balance -> acc + balance.amount }

    private fun rollback(txId: Long, groupId: GroupId): Transaction? {
        log.warn(AppMarkers.DEBT) { "each-owe rolled back tx=$txId group=${groupId.value}" }
        debtRepository.removeTransaction(txId, groupId)
        return null
    }
}
