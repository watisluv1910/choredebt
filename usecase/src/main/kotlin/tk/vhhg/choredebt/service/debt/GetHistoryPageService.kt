package tk.vhhg.choredebt.service.debt

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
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

    private val log = KotlinLogging.logger {}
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
        LogContext.setGroup(groupId)
        val page = if (filter.active) {
            debtRepository.getFilteredHistoryPage(groupId, cursor, limit, filter)
        } else {
            debtRepository.getHistoryPage(groupId, cursor, limit)
        }
        log.debug(AppMarkers.HISTORY) {
            "history-page person=${personId.value} cursor=$cursor limit=$limit " +
                "filter=${filter.active} author=${filter.authorId} participants=${filter.participantIds.size} " +
                "items=${page.items.size} next=${page.nextCursor}"
        }
        return page
    }
}
