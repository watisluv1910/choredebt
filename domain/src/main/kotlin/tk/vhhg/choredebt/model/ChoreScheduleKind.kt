package tk.vhhg.choredebt.model

/**
 * Defines how a [Chore] becomes due for a new assignment.
 */
enum class ChoreScheduleKind {
    /** Recurring after [ChoreSchedule.period] since the last event. */
    INTERVAL,
    /**
     * Like [INTERVAL], but `assignedAt` is snapped back to
     * the latest configured [weekday][ChoreSchedule.alignedWeekdays] in the group zone.
     */
    WEEKDAY_ALIGNED,
    /**
     * Always eligible when no open event exists; [ChoreSchedule.period] is
     * [ZERO][java.time.Duration.ZERO].
     */
    CONTINUOUS,
}
