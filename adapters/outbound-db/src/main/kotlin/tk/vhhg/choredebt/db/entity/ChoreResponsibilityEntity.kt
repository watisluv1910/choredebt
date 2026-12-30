@file:Suppress("JpaDataSourceORMInspection")

package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreResponsibility
import tk.vhhg.choredebt.model.PersonId
import java.io.Serializable
import java.time.LocalDate

/**
 * Composite primary key of [ChoreResponsibilityEntity]
 * (`chore_id`, `person_id`).
 */
@Embeddable
data class ChoreResponsibilityId(
    @Column(name = "chore_id")
    val choreId: Long = 0,
    @Column(name = "person_id")
    val personId: Int = 0,
) : Serializable

/**
 * JPA mapping of [ChoreResponsibility] onto `chore_responsibilities`.
 *
 * Assigns a person to a chore. `days_missed` accumulates overdue days;
 * `last_increment_date` is the last local date a miss was counted. `paused`
 * marks rows switched off together with the person's participation.
 *
 */
@Entity
@Table(name = "chore_responsibilities")
class ChoreResponsibilityEntity(
    @EmbeddedId
    val id: ChoreResponsibilityId,

    @Column(name = "active", nullable = false)
    val active: Boolean,

    @Column(name = "days_missed", nullable = false)
    val daysMissed: Int = 0,

    @Column(name = "last_increment_date")
    val lastIncrementDate: LocalDate? = null,

    @Column(name = "paused", nullable = false)
    val paused: Boolean = false,
)

/**
 * Maps this row to [ChoreResponsibility].
 *
 * @return domain assignment.
 */
fun ChoreResponsibilityEntity.toDomain() = ChoreResponsibility(
    choreId = ChoreId(id.choreId),
    personId = PersonId(id.personId),
    active = active,
    daysMissed = daysMissed,
    lastIncrementDate = lastIncrementDate,
    paused = paused,
)

/**
 * Maps this assignment to a [ChoreResponsibilityEntity].
 *
 * @return persistable row with [ChoreResponsibilityId] key.
 */
fun ChoreResponsibility.toEntity() = ChoreResponsibilityEntity(
    id = ChoreResponsibilityId(choreId.value, personId.value),
    active = active,
    daysMissed = daysMissed,
    lastIncrementDate = lastIncrementDate,
    paused = paused,
)
