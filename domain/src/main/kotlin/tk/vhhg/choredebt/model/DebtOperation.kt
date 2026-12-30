package tk.vhhg.choredebt.model

import java.time.Instant

/**
 * Represents one directed obligation between two people in a group.
 *
 * `person1` / `person2` are ordered by id (`person1.id < person2.id`),
 * matching repository calls where `personId < obligorId`. Who owes whom is
 * derived from the sign of `amount` (cents):
 *
 * - `amount > 0` – `person2` owes `person1`
 *   (`lender = person1`, `obligor = person2`).
 * - `amount < 0` – `person1` owes `person2`
 *   (`lender = person2`, `obligor = person1`).
 *
 * Presentation code (for example history rows) performs that derivation; this model
 * stores the signed pair as-is. Construction throws [IllegalArgumentException]
 * when the person ids are not strictly increasing. Other fields:
 *
 * - `transactionId` – groups rows written together as one logical split.
 * - `cancelled` – optional cancellation marker; `null` means the
 *   operation is not cancelled.
 * - `hasCorrespondingDebt` – `true` when this [RETURN][OperationType.RETURN]
 *   is the first half of a two-row split that also records a following
 *   [DEBT][OperationType.DEBT] after the previous balance is fully repaid.
 * - `createdBy` – person who recorded the operation; `null` for automatic
 *   fines and for rows stored before authors were persisted (see [author]).
 *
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
    val hasCorrespondingDebt: Boolean = false,
    val createdBy: PersonId? = null,
) {
    init {
        require(person1.id < person2.id) {
            "person1 must be less than person2 ($this)"
        }
    }

    /**
     * Person who added this operation, or `null` when nobody did.
     *
     * Rows without `createdBy` fall back to the lender, which is how authorship
     * was derived before it was stored. Automatic fines
     * ([CHORE][OperationType.CHORE]) have no author.
     *
     */
    val author: PersonId?
        get() = createdBy ?: when {
            operationType == OperationType.CHORE -> null
            amount < 0L -> person2.id
            else -> person1.id
        }
}
