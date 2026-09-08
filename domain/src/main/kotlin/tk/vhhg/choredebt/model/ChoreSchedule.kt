package tk.vhhg.choredebt.model

import java.time.DayOfWeek
import java.time.Duration

/**
 * Represents when a [Chore] should receive a new open event.
 *
 * Non-obvious fields and construction rules:
 *
 * - `period` – must be positive unless `kind` is
 *   [CONTINUOUS][ChoreScheduleKind.CONTINUOUS] (then [ZERO][java.time.Duration.ZERO]).
 * - `alignedWeekdays` – one or more days required when `kind` is
 *   [WEEKDAY_ALIGNED][ChoreScheduleKind.WEEKDAY_ALIGNED]; otherwise unused.
 *
 */
data class ChoreSchedule(
    val kind: ChoreScheduleKind,
    val period: Duration,
    val alignedWeekdays: Set<DayOfWeek> = emptySet(),
) {
    init {
        if (kind != ChoreScheduleKind.CONTINUOUS) {
            require(!period.isNegative && !period.isZero) { "Period must be positive for $kind" }
        }
        if (kind == ChoreScheduleKind.WEEKDAY_ALIGNED) {
            require(alignedWeekdays.isNotEmpty()) { "Weekday-aligned chores need at least one weekday" }
        }
    }

    /** First configured weekday, retained for single-day callers. */
    val alignedWeekday: DayOfWeek?
        get() = alignedWeekdays.minByOrNull { it.value }

    companion object {
        /**
         * Build an interval schedule.
         *
         * @param period positive duration between assignments.
         *
         * @return schedule of kind [INTERVAL][ChoreScheduleKind.INTERVAL].
         */
        fun interval(period: Duration) = ChoreSchedule(ChoreScheduleKind.INTERVAL, period)

        /**
         * Build a weekday-aligned interval schedule.
         *
         * @param period  positive duration between assignments.
         * @param weekday weekday to which `assignedAt` is snapped.
         *
         * @return schedule of kind [WEEKDAY_ALIGNED][ChoreScheduleKind.WEEKDAY_ALIGNED].
         */
        fun weekdayAligned(period: Duration, weekday: DayOfWeek) =
            weekdayAligned(period, setOf(weekday))

        /**
         * Build a schedule aligned to any of the supplied weekdays.
         */
        fun weekdayAligned(period: Duration, weekdays: Set<DayOfWeek>) =
            ChoreSchedule(ChoreScheduleKind.WEEKDAY_ALIGNED, period, weekdays)

        /**
         * Build a continuous schedule (due whenever no open event exists).
         *
         * @return schedule of kind [CONTINUOUS][ChoreScheduleKind.CONTINUOUS] with a zero period.
         */
        fun continuous() = ChoreSchedule(ChoreScheduleKind.CONTINUOUS, Duration.ZERO)
    }
}
