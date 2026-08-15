package tk.vhhg.choredebt.model

import java.time.Instant

/**
 * One directed obligation between two people in a group.
 *
 * [person1] / [person2] are ordered by id (`person1.id < person2.id`). Who owes whom is derived from
 * the sign of [amount]:
 * - `amount > 0` → person2 owes person1 (`lender = person1`, `obligor = person2`)
 * - `amount < 0` → person1 owes person2 (`lender = person2`, `obligor = person1`)
 *
 * Presentation code (e.g. history rows) performs that derivation; this model stores the signed pair as-is.
 */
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
