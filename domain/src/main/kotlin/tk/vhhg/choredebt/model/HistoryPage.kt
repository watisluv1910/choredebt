package tk.vhhg.choredebt.model

data class HistoryPage(
    val items: List<DebtOperation>,
    val nextCursor: Long?,
)
