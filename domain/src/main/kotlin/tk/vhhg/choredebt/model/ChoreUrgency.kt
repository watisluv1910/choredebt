package tk.vhhg.choredebt.model

/**
 * Defines how soon an open assignment should be treated as urgent.
 * Derived by [ChoreRules.urgency] from assignment age versus the chore’s
 * overdue window.
 */
enum class ChoreUrgency {
    /** Age is below the warning threshold. */
    NORMAL,
    /**
     * Age is within [ChoreRules.WARNING_DAYS_BEFORE_OVERDUE] days of becoming
     * overdue.
     */
    WARNING,
    /** Age has reached the chore’s overdue threshold. */
    OVERDUE,
}
