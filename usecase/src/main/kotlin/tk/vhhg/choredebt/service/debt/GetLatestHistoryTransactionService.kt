package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryTransaction
import tk.vhhg.choredebt.port.DebtRepository

/**
 * Newest transaction in a group (SSE / latest-history cache stub).
 */
@Service
class GetLatestHistoryTransactionService(
    private val debtRepository: DebtRepository,
) {
    @Transactional
    operator fun invoke(groupId: GroupId): HistoryTransaction? =
        debtRepository.getLastTransaction(groupId).toHistoryTransaction()
}
