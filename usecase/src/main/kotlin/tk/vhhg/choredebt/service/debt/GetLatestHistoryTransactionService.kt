package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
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
    /**
     * Load the group's most recent transaction.
     *
     * @param groupId group whose latest history entry is requested.
     *
     * @return the newest [HistoryTransaction], or `null` if the group has no operations.
     */
    @Transactional
    operator fun invoke(groupId: GroupId): HistoryTransaction? =
        debtRepository.getLastTransaction(groupId).toHistoryTransaction()
}
