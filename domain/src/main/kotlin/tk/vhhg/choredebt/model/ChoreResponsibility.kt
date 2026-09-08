package tk.vhhg.choredebt.model

import java.time.LocalDate

/**
 * Represents a person’s eligibility and missed-day counters for one [Chore].
 *
 * Non-obvious fields:
 *
 * - `active` – whether the person may be assigned this chore.
 * - `daysMissed` – count of overdue local days charged to fairness.
 * - `lastIncrementDate` – group-local date of the last missed-day increment;
 *   `null` if never incremented. [ChoreRules.shouldIncrementMissed]
 *   uses it to increment at most once per day.
 *
 */
data class ChoreResponsibility(
    val choreId: ChoreId,
    val personId: PersonId,
    val active: Boolean,
    val daysMissed: Int = 0,
    val lastIncrementDate: LocalDate? = null,
)
