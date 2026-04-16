package tk.vhhg.choredebt.model

data class Transaction(
    val participants: Int,
    val totalAmount: Long,
    val eachAmount: Long,
    val body: List<DebtOperation>
)
