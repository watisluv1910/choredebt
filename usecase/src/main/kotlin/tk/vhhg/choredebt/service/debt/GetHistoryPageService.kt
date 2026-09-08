package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.HistoryPage
import tk.vhhg.choredebt.model.HistoryPageFilter
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository

/**
 * Application service that loads a cursor-paginated page of history transactions
 * for the DivKit history screen.
 *
 * Pagination is keyed by `transactionId`, not by individual operation row ids.
 * `cursor` and [nextCursor][HistoryPage.nextCursor] are `transactionId`
 * values. `limit` counts transactions, not individual [tk.vhhg.choredebt.model.DebtOperation]s.
 * Pages are ordered from the newest transaction to oldest.
 *
 */
@Service
class GetHistoryPageService(
    private val debtRepository: DebtRepository,
    private val personRepository: PersonRepository,
) {
    /**
     * Load one page of [tk.vhhg.choredebt.model.HistoryTransaction]s for the actor's group.
     *
     * @param personId member whose group history is requested.
     * @param cursor   last `transactionId` from the previous page, or `null` for the first page.
     * @param limit    maximum number of transactions to return.
     * @param filter   author, participant, and `createdAt` bounds; ignored when empty.
     *
     * @return a [HistoryPage]; empty with a `null` next cursor when the person has no group.
     */
    @Transactional
    operator fun invoke(
        personId: PersonId,
        cursor: Long?,
        limit: Int,
        filter: HistoryPageFilter = HistoryPageFilter.NONE,
    ): HistoryPage {
        val groupId = personRepository[personId]?.groupId
            ?: return HistoryPage(emptyList(), null)
        return if (filter.active) {
            debtRepository.getFilteredHistoryPage(groupId, cursor, limit, filter)
        } else {
            debtRepository.getHistoryPage(groupId, cursor, limit)
        }
    }
}
