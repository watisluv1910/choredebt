package tk.vhhg.choredebt.div

/**
 * JSON body of `GET /div/history`.
 *
 * @param items DivKit card JSON strings (transactions, date markers, or a `NoHistoryRow`)
 * @param nextCursor `transactionId` to pass as `cursor` on the next request, or
 * `null` at the end of history
 */
data class HistoryPageDTO(
    val items: List<String>,
    val nextCursor: Long?,
)
