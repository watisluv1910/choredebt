package tk.vhhg.choredebt.web

import tk.vhhg.choredebt.model.HistoryPage
import tk.vhhg.choredebt.model.HistoryTransaction
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.debt.GetHistoryPageService
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Optional history list filters from the browser query string.
 *
 * @param authorId creator of the transaction (lender on the first operation), or `null`.
 * @param participantId person who appears on any operation in the transaction, or `null`.
 * @param from inclusive lower bound on `createdAt`, or `null`.
 * @param toInclusive inclusive upper bound on `createdAt`, or `null`.
 * @param authorRaw original `author` query value for the form.
 * @param participantRaw original `participant` query value for the form.
 * @param fromRaw original `from` query value for the form.
 * @param toRaw original `to` query value for the form.
 * @param expanded whether the filter disclosure should stay open.
 */
data class HistoryFilter(
    val authorId: Int? = null,
    val participantId: Int? = null,
    val from: Instant? = null,
    val toInclusive: Instant? = null,
    val authorRaw: String = "",
    val participantRaw: String = "",
    val fromRaw: String = "",
    val toRaw: String = "",
    val expanded: Boolean = false,
) {
    /** Whether any criterion is set. */
    val active: Boolean
        get() = authorId != null || participantId != null || from != null || toInclusive != null

    /**
     * Whether `tx` satisfies every set criterion.
     *
     * @param tx one history group.
     *
     * @return `true` when the transaction should be shown.
     */
    fun matches(tx: HistoryTransaction): Boolean {
        if (authorId != null && authorOf(tx).value != authorId) return false
        if (participantId != null && !tx.operations.any { op ->
                op.person1.id.value == participantId || op.person2.id.value == participantId
            }
        ) {
            return false
        }
        if (from != null && tx.createdAt < from) return false
        if (toInclusive != null && tx.createdAt.isAfter(toInclusive)) return false
        return true
    }

    companion object {
        /** Same page size as the unfiltered history list. */
        const val PAGE_SIZE = 20
        private const val SCAN_BATCH = 40
        private const val MAX_BATCHES = 40

        /**
         * Parse query-string fields. Blank or invalid person ids and datetimes
         * are ignored. Each datetime is parsed independently as a prefix of
         * `dd.MM.yyyy HH:mm` (see [HistoryDateTime]).
         *
         * @param author `author` query value.
         * @param participant `participant` query value.
         * @param from `Дата и время с` value.
         * @param to `Дата и время по` value.
         * @param expanded keep the filter disclosure open.
         * @param now Moscow wall clock used to fill missing month/year.
         *
         * @return parsed filter, with raw strings preserved for the form.
         */
        fun parse(
            author: String?,
            participant: String?,
            from: String?,
            to: String?,
            expanded: Boolean = false,
            now: ZonedDateTime = ZonedDateTime.now(HistoryDateTime.ZONE),
        ): HistoryFilter {
            val fromParts = HistoryDateTime.parseParts(from)
            val toParts = HistoryDateTime.parseParts(to)
            val bothDayOnly = fromParts?.dayOnly == true && toParts?.dayOnly == true
            return HistoryFilter(
                authorId = author?.toIntOrNull(),
                participantId = participant?.toIntOrNull(),
                from = fromParts?.let {
                    HistoryDateTime.resolve(it, toBound = false, now, bothDayOnly)
                },
                toInclusive = toParts?.let {
                    HistoryDateTime.resolve(it, toBound = true, now, bothDayOnly)
                },
                authorRaw = author.orEmpty(),
                participantRaw = participant.orEmpty(),
                fromRaw = from.orEmpty(),
                toRaw = to.orEmpty(),
                expanded = expanded,
            )
        }

        /**
         * Person who created the transaction: the lender on the first operation.
         *
         * @param tx grouped history row; `operations` is non-empty.
         *
         * @return `person1` when `amount >= 0`, otherwise `person2`.
         */
        fun authorOf(tx: HistoryTransaction): PersonId {
            val op = tx.operations.first()
            return if (op.amount < 0L) op.person2.id else op.person1.id
        }

        /**
         * Load one page, scanning extra repository pages when a filter is active.
         *
         * @param getHistoryPageService unfiltered cursor pager.
         * @param personId viewer.
         * @param cursor exclusive `transactionId` cursor, or `null`.
         * @param filter parsed query filters.
         *
         * @return up to [PAGE_SIZE] matching transactions.
         */
        fun loadPage(
            getHistoryPageService: GetHistoryPageService,
            personId: PersonId,
            cursor: Long?,
            filter: HistoryFilter,
        ): HistoryPage {
            if (!filter.active) {
                return getHistoryPageService(personId, cursor, PAGE_SIZE)
            }
            val items = ArrayList<HistoryTransaction>(PAGE_SIZE)
            var scan = cursor
            repeat(MAX_BATCHES) {
                val page = getHistoryPageService(personId, scan, SCAN_BATCH)
                if (page.items.isEmpty()) return HistoryPage(items, null)
                for (tx in page.items) {
                    if (!filter.matches(tx)) continue
                    items.add(tx)
                    if (items.size == PAGE_SIZE) {
                        val moreAfter =
                            page.items.last().transactionId != tx.transactionId ||
                                page.nextCursor != null
                        return HistoryPage(items, if (moreAfter) tx.transactionId else null)
                    }
                }
                val next = page.nextCursor ?: return HistoryPage(items, null)
                scan = next
            }
            return HistoryPage(items, items.lastOrNull()?.transactionId)
        }
    }
}
