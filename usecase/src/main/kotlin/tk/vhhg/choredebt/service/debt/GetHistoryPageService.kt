package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.HistoryPage
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository

/**
 * Cursor-paginated history of transactions for the DivKit history screen.
 *
 * [cursor] / [HistoryPage.nextCursor] are `transactionId` values (not operation row ids).
 * [limit] counts transactions.
 */
@Service
class GetHistoryPageService(
    private val debtRepository: DebtRepository,
    private val personRepository: PersonRepository,
) {
    @Transactional
    operator fun invoke(personId: PersonId, cursor: Long?, limit: Int): HistoryPage {
        val groupId = personRepository[personId]?.groupId
            ?: return HistoryPage(emptyList(), null)
        return debtRepository.getHistoryPage(groupId, cursor, limit)
    }
}
