package tk.vhhg.choredebt.model

/**
 * Represents the result of splitting an amount among several obligors.
 *
 * Amounts are cents:
 *
 * - `participants` – number of obligors passed into the split.
 * - `eachAmount` – per-person share.
 * - `totalAmount` – `eachAmount` times `participants`.
 * - `body` – persisted [DebtOperation] rows of the split (may be empty).
 *
 */
data class Transaction(
    val participants: Int,
    val totalAmount: Long,
    val eachAmount: Long,
    val body: List<DebtOperation>
)
