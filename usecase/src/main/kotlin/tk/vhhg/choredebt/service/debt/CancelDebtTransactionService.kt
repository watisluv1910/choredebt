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
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.notifyGroupDebtsChanged

/**
 * Application service that cancels the group's latest debt transaction when the actor created it.
 */
@Service
class CancelDebtTransactionService(
    val debtRepository: DebtRepository,
    val personRepository: PersonRepository,
    private val liveUpdates: GroupDebtsChangedPort = NoOpGroupDebtsChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Latest group transaction if the actor owns it, without removing it.
     *
     * @param personId actor who would cancel.
     *
     * @return operations of the last transaction, or `null` when there is none or the actor does not own it.
     */
    @Transactional(readOnly = true)
    fun peek(personId: PersonId): List<DebtOperation>? {
        val groupId = personRepository[personId]?.groupId ?: return null
        val tx = debtRepository.getLastTransaction(groupId)

        if (tx.isEmpty()) return null
        if (!personId.ownsTx(tx[0])) {
            log.debug(AppMarkers.HISTORY) {
                "cancel peek denied person=${personId.value} tx=${tx[0].transactionId}"
            }
            return null
        }

        return tx
    }

    /**
     * Cancel the latest group transaction if the actor owns it.
     *
     * Ownership is the first operation's lender: [DebtOperation.person1] when
     * `amount > 0`, otherwise [DebtOperation.person2]. Live-update listeners
     * are notified only after a successful commit.
     *
     * @param personId actor requesting cancellation.
     *
     * @return removed operations, or `null` if there is no last transaction or the actor does not own it.
     */
    @Transactional
    operator fun invoke(personId: PersonId): List<DebtOperation>? {
        val tx = peek(personId) ?: run {
            log.warn(AppMarkers.HISTORY) { "cancel denied person=${personId.value}" }
            return null
        }

        val groupId = tx[0].groupId
        LogContext.setGroup(groupId)

        debtRepository.removeTransaction(tx[0].transactionId, groupId)
        notifyGroupDebtsChanged(liveUpdates, groupId)
        log.info(AppMarkers.HISTORY) {
            "cancelled tx=${tx[0].transactionId} ops=${tx.size} person=${personId.value}"
        }
        return tx
    }

    private fun PersonId.ownsTx(op1: DebtOperation): Boolean {
        if (op1.amount > 0 && op1.person1.id != this) return false
        if (op1.amount < 0 && op1.person2.id != this) return false
        return true
    }
}
