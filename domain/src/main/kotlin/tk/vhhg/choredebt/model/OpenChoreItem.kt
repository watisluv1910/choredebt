package tk.vhhg.choredebt.model

/**
 * Represents an open [ChoreEvent] together with its chore, assignee, and urgency.
 */
data class OpenChoreItem(
    val event: ChoreEvent,
    val chore: Chore,
    val assignedPerson: Person,
    val urgency: ChoreUrgency,
)
