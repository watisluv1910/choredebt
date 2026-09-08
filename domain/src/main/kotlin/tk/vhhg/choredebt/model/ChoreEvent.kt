package tk.vhhg.choredebt.model

import java.time.Instant

/**
 * Represents one assignment of a [Chore] to a person.
 *
 * `lateSeconds` is elapsed seconds from `assignedAt` to
 * `completedAt` (not a boolean). It is `null` while the event is
 * open. Other fields:
 *
 * - `takenBy` – person who claimed the event, if anyone took it over.
 * - `completedBy` – person who marked it done; `null` while open.
 *
 */
data class ChoreEvent(
    val id: ChoreEventId,
    val choreId: ChoreId,
    val groupId: GroupId,
    val assignedPersonId: PersonId,
    val assignedAt: Instant,
    val takenBy: PersonId? = null,
    val completedAt: Instant? = null,
    val completedBy: PersonId? = null,
    val lateSeconds: Long? = null,
) {
    /**
     * Return whether this event is still open.
     *
     * @return `true` when `completedAt` is `null`.
     */
    val isOpen: Boolean get() = completedAt == null
}
