package tk.vhhg.choredebt.model

/**
 * Represents the net obligation between two people in a group.
 *
 * `person1` / `person2` follow the same id order as [DebtOperation]
 * (`person1.id < person2.id`). `amount` is cents with the same sign rule:
 *
 * - `amount > 0` – `person2` owes `person1`.
 * - `amount < 0` – `person1` owes `person2`.
 *
 */
data class Balance(
    val person1: Person,
    val person2: Person,
    val amount: Long
) {
    init {
        require(person1.id < person2.id) {
            "person1 must be less than person2 ($this)"
        }
    }
}
