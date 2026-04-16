package tk.vhhg.choredebt.model

import java.time.Instant

data class DebtOperation(
    val id: Long,
    val person1: Person,
    val person2: Person,
    val amount: Long,
    val createdAt: Instant,
    val groupId: GroupId,
    val operationType: OperationType,
    val transactionId: Long,
    val reason: String,
    val cancelled: Long? = null,
    val hasCorrespondingDebt: Boolean = false
) {
    init {
        require(person1.id < person2.id) {
            "person1 must be less than person2 ($this)"
        }
    }
}
