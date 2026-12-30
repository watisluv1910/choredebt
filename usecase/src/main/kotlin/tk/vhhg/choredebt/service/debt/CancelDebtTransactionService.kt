package tk.vhhg.choredebt.service.debt

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.port.NoOpGroupDebtsChangedPort
import tk.vhhg.choredebt.port.NoOpPushDeliveryPort
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.PushDeliveryPort
import tk.vhhg.choredebt.service.PushFormatter
import tk.vhhg.choredebt.service.notifyGroupDebtsChanged
import tk.vhhg.choredebt.service.pushAfterCommit

/**
 * Application service that cancels the group's latest debt transaction when the actor created it.
 *
 * Automatic fines are skipped: nobody can cancel them, and they must not keep
 * people from correcting their own mistake.
 */
@Service
class CancelDebtTransactionService(
    val debtRepository: DebtRepository,
    val personRepository: PersonRepository,
    private val liveUpdates: GroupDebtsChangedPort = NoOpGroupDebtsChangedPort,
    private val push: PushDeliveryPort = NoOpPushDeliveryPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Latest group transaction if the actor added it, without removing it.
     *
     * @param personId actor who would cancel.
     *
     * @return operations of the last transaction, or `null` when there is none or somebody else added it.
     */
    @Transactional(readOnly = true)
    fun peek(personId: PersonId): List<DebtOperation>? {
        val groupId = personRepository[personId]?.groupId ?: return null
        val tx = debtRepository.getLastManualTransaction(groupId)

        if (tx.isEmpty()) return null
        if (tx[0].author != personId) {
            log.debug(AppMarkers.HISTORY) {
                "cancel peek denied person=${personId.value} tx=${tx[0].transactionId}"
            }
            return null
        }

        return tx
    }

    /**
     * Cancel the latest group transaction if the actor added it.
     *
     * Ownership is the first operation's [author][DebtOperation.author].
     * Live-update listeners and the counterparts' devices are notified only
     * after a successful commit.
     *
     * @param personId              actor requesting cancellation.
     * @param expectedTransactionId transaction the actor confirmed; when it is no longer the latest one
     *                              nothing is removed. `null` skips the check.
     *
     * @return removed operations, or `null` if there is no last transaction, it is not the expected one,
     *         or somebody else added it.
     */
    @Transactional
    operator fun invoke(personId: PersonId, expectedTransactionId: Long? = null): List<DebtOperation>? {
        val actor = personRepository[personId] ?: return null
        debtRepository.lockBalances(actor.groupId)
        val tx = peek(personId)
            ?.takeIf { expectedTransactionId == null || it[0].transactionId == expectedTransactionId }
            ?: run {
                log.warn(AppMarkers.HISTORY) { "cancel denied person=${personId.value}" }
                return null
            }

        val groupId = tx[0].groupId
        LogContext.setGroup(groupId)

        debtRepository.removeTransaction(tx[0].transactionId, groupId)
        notifyGroupDebtsChanged(liveUpdates, groupId)
        tx.byCounterpart(personId).forEach { (counterpart, operations) ->
            pushAfterCommit(push, listOf(counterpart), PushFormatter.debtCancelled(actor, operations))
        }
        log.info(AppMarkers.HISTORY) {
            "cancelled tx=${tx[0].transactionId} ops=${tx.size} person=${personId.value}"
        }
        return tx
    }
}
