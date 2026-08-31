package tk.vhhg.choredebt.model

/**
 * One page of history transactions for cursor pagination.
 *
 * [nextCursor] is the [HistoryTransaction.transactionId] of the last item when more pages
 * exist; `null` means the end of history. The client echoes it as `cursor` on the next request.
 */
data class HistoryPage(
    val items: List<HistoryTransaction>,
    val nextCursor: Long?,
)
