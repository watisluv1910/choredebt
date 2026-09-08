@file:Suppress("JpaDataSourceORMInspection")

package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.SequenceGenerator
import jakarta.persistence.Table
import tk.vhhg.choredebt.model.ChoreEvent
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant

/**
 * JPA mapping of [ChoreEvent] onto the `chore_events` table.
 *
 * One assignment/completion cycle of a chore. `assigned_at` and
 * `completed_at` are Unix seconds. `late_seconds` (`late` in
 * the domain sense) is elapsed seconds between assignment and completion, not
 * a timestamp. At most one row per chore may have `completed_at` null.
 *
 */
@Entity
@Table(name = "chore_events")
class ChoreEventEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "chore_events_seq")
    @SequenceGenerator(name = "chore_events_seq", sequenceName = "chore_events_id_seq", allocationSize = 1)
    val id: Long = 0,

    @Column(name = "chore_id", nullable = false)
    val choreId: Long,

    @Column(name = "group_id", nullable = false)
    val groupId: Int,

    @Column(name = "assigned_person_id", nullable = false)
    val assignedPersonId: Int,

    @Column(name = "assigned_at", nullable = false)
    val assignedAt: Long,

    @Column(name = "taken_by")
    val takenBy: Int? = null,

    @Column(name = "completed_at")
    val completedAt: Long? = null,

    @Column(name = "completed_by")
    val completedBy: Int? = null,

    @Column(name = "late_seconds")
    val lateSeconds: Long? = null,
)

/**
 * Maps this row to [ChoreEvent].
 *
 * @return domain event with instants rebuilt from Unix seconds.
 */
fun ChoreEventEntity.toDomain() = ChoreEvent(
    id = ChoreEventId(id),
    choreId = ChoreId(choreId),
    groupId = GroupId(groupId),
    assignedPersonId = PersonId(assignedPersonId),
    assignedAt = Instant.ofEpochSecond(assignedAt),
    takenBy = takenBy?.let(::PersonId),
    completedAt = completedAt?.let(Instant::ofEpochSecond),
    completedBy = completedBy?.let(::PersonId),
    lateSeconds = lateSeconds,
)

/**
 * Maps this event to a [ChoreEventEntity].
 *
 * A domain id of `0` is stored as `0` so JPA can generate a new key.
 * Instants are written as Unix seconds.
 *
 * @return persistable row.
 */
fun ChoreEvent.toEntity() = ChoreEventEntity(
    id = if (id.value == 0L) 0 else id.value,
    choreId = choreId.value,
    groupId = groupId.value,
    assignedPersonId = assignedPersonId.value,
    assignedAt = assignedAt.epochSecond,
    takenBy = takenBy?.value,
    completedAt = completedAt?.epochSecond,
    completedBy = completedBy?.value,
    lateSeconds = lateSeconds,
)
