package tk.vhhg.choredebt.model

import java.time.Instant

/**
 * Optional constraints for [tk.vhhg.choredebt.port.DebtRepository.getFilteredHistoryPage].
 *
 * @param authorId creator of the transaction ([DebtOperation.author] of the first operation), or `null`.
 * @param participantIds people who may appear on any operation in the transaction.
 * @param from inclusive lower bound on the first operation's `createdAt`, or `null`.
 * @param toInclusive inclusive upper bound on the first operation's `createdAt`, or `null`.
 */
data class HistoryPageFilter(
    val authorId: Int? = null,
    val participantIds: Set<Int> = emptySet(),
    val from: Instant? = null,
    val toInclusive: Instant? = null,
) {
    /** Whether any criterion is set. */
    val active: Boolean
        get() = authorId != null || participantIds.isNotEmpty() || from != null || toInclusive != null

    companion object {
        /** Unfiltered page: same result as [tk.vhhg.choredebt.port.DebtRepository.getHistoryPage]. */
        val NONE = HistoryPageFilter()
    }
}
