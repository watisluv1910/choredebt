package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryTransaction
import tk.vhhg.choredebt.port.DebtRepository

/**
 * Loads one history transaction by id (e.g. date-marker seeding across page boundaries).
 */
@Service
class GetHistoryTransactionService(
    private val debtRepository: DebtRepository,
) {
    @Transactional
    operator fun invoke(groupId: GroupId, transactionId: Long): HistoryTransaction? =
        debtRepository.getTransaction(groupId, transactionId).toHistoryTransaction()
}
