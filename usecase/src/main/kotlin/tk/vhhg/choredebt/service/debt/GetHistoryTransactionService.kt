package tk.vhhg.choredebt.service.debt

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryTransaction
import tk.vhhg.choredebt.port.DebtRepository

/**
 * Application service that loads one [HistoryTransaction] by id.
 *
 * Used when seeding date markers across page boundaries.
 *
 */
@Service
class GetHistoryTransactionService(
    private val debtRepository: DebtRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Load a single history transaction for the group.
     *
     * @param groupId       group that owns the transaction.
     * @param transactionId id shared by every [tk.vhhg.choredebt.model.DebtOperation] in the transaction.
     *
     * @return the assembled [HistoryTransaction], or `null` if no operations exist for that id.
     */
    @Transactional
    operator fun invoke(groupId: GroupId, transactionId: Long): HistoryTransaction? {
        LogContext.setGroup(groupId)
        val tx = debtRepository.getTransaction(groupId, transactionId).toHistoryTransaction()
        log.debug(AppMarkers.HISTORY) {
            "history-tx group=${groupId.value} tx=$transactionId found=${tx != null} ops=${tx?.operations?.size ?: 0}"
        }
        return tx
    }
}
