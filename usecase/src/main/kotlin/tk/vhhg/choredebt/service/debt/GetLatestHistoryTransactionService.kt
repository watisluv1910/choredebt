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
 * Application service that loads the newest [HistoryTransaction] in a group.
 *
 * Intended for SSE and latest-history cache stubs.
 *
 */
@Service
class GetLatestHistoryTransactionService(
    private val debtRepository: DebtRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Load the group's most recent transaction.
     *
     * @param groupId group whose latest history entry is requested.
     *
     * @return the newest [HistoryTransaction], or `null` if the group has no operations.
     */
    @Transactional
    operator fun invoke(groupId: GroupId): HistoryTransaction? {
        LogContext.setGroup(groupId)
        val tx = debtRepository.getLastTransaction(groupId).toHistoryTransaction()
        log.debug(AppMarkers.HISTORY) {
            "history-latest group=${groupId.value} tx=${tx?.transactionId} ops=${tx?.operations?.size ?: 0}"
        }
        return tx
    }
}
