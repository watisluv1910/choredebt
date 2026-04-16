package tk.vhhg.choredebt.db.aggregate

interface BalanceAggregate {
    fun getPerson1(): Int
    fun getPerson2(): Int
    fun getAmount(): Long
}
