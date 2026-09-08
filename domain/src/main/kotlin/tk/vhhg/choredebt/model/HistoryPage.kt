package tk.vhhg.choredebt.model

/**
 * Represents one page of history keyed by transaction, not by individual operation.
 *
 * `nextCursor` is the [HistoryTransaction.transactionId] of the last
 * item when more pages exist; `null` means the end of history. The client
 * echoes it as `cursor` on the next request. `items` is the current
 * page of [HistoryTransaction]s.
 *
 */
data class HistoryPage(
    val items: List<HistoryTransaction>,
    val nextCursor: Long?,
)
