package tk.vhhg.choredebt.model

/**
 * Represents a recurring household chore in a group.
 *
 * `code` is a stable lowercase slug (not a numeric id). Well-known values
 * include [trash][ChoreRules.CODE_TRASH] and [dishes][ChoreRules.CODE_DISHES].
 * Automatic fines are off unless both this chore and [GroupChoreSettings]
 * enable them. Construction validates `code`, a non-blank `name`,
 * positive `overdueAfterDays` / `missPrice`, and non-negative
 * `penaltyAmountCents`. Other fields:
 *
 * - `overdueAfterDays` – days until [OVERDUE][ChoreUrgency.OVERDUE]; default [ChoreRules.DEFAULT_OVERDUE_DAYS].
 * - `missPrice` – fairness divisor for missed days; default [ChoreRules.DEFAULT_MISS_PRICE].
 * - `punishable` – whether overdue nagging and fines may apply; default `true`.
 * - `penaltyEnabled` – chore-level automatic fines; default `false`.
 * - `penaltyAmountCents` – fine per counterpart in cents; default [ChoreRules.DEFAULT_PENALTY_CENTS].
 * - `archived` – hidden from the active catalog when `true`.
 *
 */
data class Chore(
    val id: ChoreId,
    val groupId: GroupId,
    val code: String,
    val name: String,
    val schedule: ChoreSchedule,
    val overdueAfterDays: Int = ChoreRules.DEFAULT_OVERDUE_DAYS,
    val missPrice: Int = ChoreRules.DEFAULT_MISS_PRICE,
    val punishable: Boolean = true,
    val penaltyEnabled: Boolean = false,
    val penaltyAmountCents: Long = ChoreRules.DEFAULT_PENALTY_CENTS,
    val archived: Boolean = false,
) {
    init {
        require(ChoreRules.isValidCode(code)) { "Invalid chore code: $code" }
        require(name.isNotBlank()) { "Chore name must not be blank" }
        require(overdueAfterDays > 0) { "Overdue threshold must be positive" }
        require(missPrice > 0) { "Miss price must be positive" }
        require(penaltyAmountCents >= 0) { "Penalty amount cannot be negative" }
    }
}
