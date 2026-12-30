package tk.vhhg.choredebt.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Defines shared chore timing, fairness, and code rules.
 *
 * Defaults and well-known codes:
 *
 * - [DEFAULT_OVERDUE_DAYS] – overdue window in whole days (`7`).
 * - [WARNING_DAYS_BEFORE_OVERDUE] – warning band before overdue (`3`).
 * - [DEFAULT_MISS_PRICE] – fairness divisor for missed days (`7`).
 * - [DEFAULT_PENALTY_CENTS] – default fine in cents (`20000`).
 * - [CODE_TRASH] / [CODE_DISHES] – stable slugs `trash` and `dishes`, not numeric ids.
 *
 */
object ChoreRules {
    /** Default overdue window in whole days. */
    const val DEFAULT_OVERDUE_DAYS = 7
    /** Days before the overdue threshold that count as [WARNING][ChoreUrgency.WARNING]. */
    const val WARNING_DAYS_BEFORE_OVERDUE = 3
    /** Default fairness divisor for missed days. */
    const val DEFAULT_MISS_PRICE = 7
    /** Default automatic-fine amount in cents. */
    const val DEFAULT_PENALTY_CENTS = 20_000L
    /** Longest stored chore name. */
    const val MAX_NAME_LENGTH = 255
    /** Stable code for the trash chore. */
    const val CODE_TRASH = "trash"
    /** Stable code for the dishes chore. */
    const val CODE_DISHES = "dishes"
    private val CODE_PATTERN = Regex("""^[a-z][a-z0-9_-]{0,31}$""")

    /**
     * Tell whether `code` is a valid chore slug.
     *
     * Accepted values match `^[a-z][a-z0-9_-]{0,31}$` (lowercase, up to 32
     * characters). [CODE_TRASH] and [CODE_DISHES] are valid.
     *
     * @param code candidate slug.
     *
     * @return `true` if `code` matches the pattern.
     */
    fun isValidCode(code: String): Boolean = CODE_PATTERN.matches(code)

    /**
     * Tell whether `name` can be stored as a chore name.
     *
     * @param name candidate display name.
     *
     * @return `true` if `name` is not blank and has at most [MAX_NAME_LENGTH] characters.
     */
    fun isValidName(name: String): Boolean = name.isNotBlank() && name.trim().length <= MAX_NAME_LENGTH

    /**
     * Compute assignment age in whole days.
     *
     * Matches chore-bot `current_chores` / `urgencyColor`:
     * `ageDays = (now - assignedAt + 1 hour) / 1 day`, using epoch seconds
     * and integer division by `86400`.
     *
     * @param assignedAt assignment instant.
     * @param now        evaluation instant.
     *
     * @return whole-day age used by [urgency].
     */
    fun ageDays(assignedAt: Instant, now: Instant): Long {
        val seconds = now.epochSecond - assignedAt.epochSecond + 3600
        return seconds / 86_400
    }

    /**
     * Classify how urgent an open assignment is.
     *
     * Using [ageDays] `age`:
     *
     * - `age >= overdueAfterDays` – [OVERDUE][ChoreUrgency.OVERDUE].
     * - `age >= overdueAfterDays - WARNING_DAYS_BEFORE_OVERDUE` –
     *   [WARNING][ChoreUrgency.WARNING].
     * - otherwise [NORMAL][ChoreUrgency.NORMAL].
     *
     * @param assignedAt       assignment instant.
     * @param now              evaluation instant.
     * @param overdueAfterDays overdue threshold in whole days.
     *
     * @return urgency band for the assignment.
     */
    fun urgency(
        assignedAt: Instant,
        now: Instant,
        overdueAfterDays: Int = DEFAULT_OVERDUE_DAYS,
    ): ChoreUrgency {
        val age = ageDays(assignedAt, now)
        return when {
            age >= overdueAfterDays -> ChoreUrgency.OVERDUE
            age >= overdueAfterDays - WARNING_DAYS_BEFORE_OVERDUE -> ChoreUrgency.WARNING
            else -> ChoreUrgency.NORMAL
        }
    }

    /**
     * Tell whether an open assignment is overdue.
     *
     * @param assignedAt       assignment instant.
     * @param now              evaluation instant.
     * @param overdueAfterDays overdue threshold in whole days.
     *
     * @return `true` when [urgency] is [OVERDUE][ChoreUrgency.OVERDUE].
     */
    fun isOverdue(
        assignedAt: Instant,
        now: Instant,
        overdueAfterDays: Int = DEFAULT_OVERDUE_DAYS,
    ): Boolean = urgency(assignedAt, now, overdueAfterDays) == ChoreUrgency.OVERDUE

    /**
     * Tell whether an interval (or weekday-aligned) chore is due for a new event.
     *
     * Never-assigned chores are due immediately, matching `COALESCE(latest_date, 0)`:
     * a `null` `lastEventAt` is treated as [EPOCH][java.time.Instant.EPOCH].
     * Due when `lastEventAt + period` is not after `now`.
     *
     * @param lastEventAt instant of the latest event, or `null` if none.
     * @param period      schedule period (must be positive for interval kinds).
     * @param now         evaluation instant.
     *
     * @return `true` if a new assignment may be created.
     */
    fun isIntervalDue(lastEventAt: Instant?, period: Duration, now: Instant): Boolean {
        val origin = lastEventAt ?: Instant.EPOCH
        return !origin.plus(period).isAfter(now)
    }

    /**
     * Compute the fairness score used to pick an assignee.
     *
     * `doneCount - daysMissed / missPrice`. Lower scores are preferred.
     *
     * @param doneCount  completions of this chore by the person.
     * @param daysMissed overdue days charged to the person.
     * @param missPrice  positive divisor converting missed days into score units.
     *
     * @return fairness score.
     *
     * @throws IllegalArgumentException if `missPrice` is not positive.
     */
    fun fairnessScore(doneCount: Int, daysMissed: Int, missPrice: Int): Double {
        require(missPrice > 0)
        return doneCount - daysMissed.toDouble() / missPrice
    }

    /**
     * Compute lateness as elapsed seconds, not a boolean.
     *
     * `completedAt.epochSecond - assignedAt.epochSecond`.
     *
     * @param assignedAt  assignment instant.
     * @param completedAt completion instant.
     *
     * @return elapsed seconds from assignment to completion.
     */
    fun lateSeconds(assignedAt: Instant, completedAt: Instant): Long =
        (completedAt.epochSecond - assignedAt.epochSecond)

    /**
     * Snap `instant` back to the start of `weekday` in `zone`.
     *
     * Uses the most recent occurrence of `weekday` on or before `instant`,
     * truncated to the start of that local day.
     *
     * @param instant evaluation instant.
     * @param zone    group time zone.
     * @param weekday weekday to align to.
     *
     * @return start of that local weekday as an instant.
     */
    fun alignToWeekday(instant: Instant, zone: ZoneId, weekday: DayOfWeek): Instant {
        val zoned = instant.atZone(zone)
        val daysBack = (zoned.dayOfWeek.value - weekday.value + 7) % 7
        return zoned.minusDays(daysBack.toLong()).truncatedTo(ChronoUnit.DAYS).toInstant()
    }

    /**
     * Snap an instant back to the most recent occurrence of any configured weekday.
     */
    fun alignToLatestWeekday(instant: Instant, zone: ZoneId, weekdays: Set<DayOfWeek>): Instant {
        require(weekdays.isNotEmpty()) { "At least one weekday is required" }
        return weekdays.maxOf { alignToWeekday(instant, zone, it) }
    }

    /**
     * Tell whether missed-day counters should increase today.
     *
     * Increments at most once per local day, and only while the assignment is overdue.
     *
     * @param lastIncrementDate local date of the last increment, or `null` if never.
     * @param today             current local date in the group zone.
     * @param overdue           whether the open assignment is overdue.
     *
     * @return `true` if `overdue` and `lastIncrementDate` is not `today`.
     */
    fun shouldIncrementMissed(
        lastIncrementDate: LocalDate?,
        today: LocalDate,
        overdue: Boolean,
    ): Boolean = overdue && lastIncrementDate != today
}
