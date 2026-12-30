package tk.vhhg.choredebt.model

import java.time.LocalDate

/**
 * Represents one income or expense a person keeps for themself.
 *
 * Records belong to the person, not to the group: nobody else sees them, they
 * never touch debts, and they stay with the person who joins another group.
 * Construction validates `amount` and `category`. Fields:
 *
 * - `amount` – positive amount in cents; `type` tells the direction.
 * - `category` – short free-text label used for totals.
 * - `note` – optional comment; empty when absent.
 * - `date` – calendar day chosen by the person.
 *
 */
data class PersonalRecord(
    val id: PersonalRecordId,
    val personId: PersonId,
    val type: PersonalRecordType,
    val amount: Long,
    val category: String,
    val note: String,
    val date: LocalDate,
) {
    init {
        require(amount > 0) { "Amount must be positive" }
        require(PersonalRecordRules.isValidCategory(category)) { "Invalid category" }
    }
}
