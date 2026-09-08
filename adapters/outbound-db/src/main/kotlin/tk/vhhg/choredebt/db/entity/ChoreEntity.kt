@file:Suppress("JpaDataSourceORMInspection")

package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.SequenceGenerator
import jakarta.persistence.Table
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.ChoreScheduleKind
import tk.vhhg.choredebt.model.GroupId
import java.time.DayOfWeek
import java.time.Duration

/**
 * JPA mapping of [Chore] onto the `chores` table.
 *
 * One recurring household task per row. `code` is a stable, group-scoped
 * identifier (unique with `group_id`). `penalty_amount_cents` is in
 * cents; `miss_price` is a fairness weight, not a money amount.
 * `period_seconds` stores the schedule period; `aligned_weekdays`
 * stores comma-separated ISO-8601 [DayOfWeek.getValue] values. The legacy
 * `aligned_weekday` column is retained for compatibility.
 *
 */
@Entity
@Table(name = "chores")
class ChoreEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "chores_seq")
    @SequenceGenerator(name = "chores_seq", sequenceName = "chores_id_seq", allocationSize = 1)
    val id: Long = 0,

    @Column(name = "group_id", nullable = false)
    val groupId: Int,

    @Column(name = "code", nullable = false)
    val code: String,

    @Column(name = "name", nullable = false)
    val name: String,

    @Column(name = "schedule_kind", nullable = false)
    val scheduleKind: String,

    @Column(name = "period_seconds", nullable = false)
    val periodSeconds: Long,

    @Column(name = "aligned_weekday")
    val alignedWeekday: Int? = null,

    @Column(name = "aligned_weekdays")
    val alignedWeekdays: String? = null,

    @Column(name = "overdue_after_days", nullable = false)
    val overdueAfterDays: Int,

    @Column(name = "miss_price", nullable = false)
    val missPrice: Int,

    @Column(name = "punishable", nullable = false)
    val punishable: Boolean = true,

    @Column(name = "penalty_enabled", nullable = false)
    val penaltyEnabled: Boolean = false,

    @Column(name = "penalty_amount_cents", nullable = false)
    val penaltyAmountCents: Long = 20_000,

    @Column(name = "archived", nullable = false)
    val archived: Boolean = false,
)

/**
 * Maps this row to [Chore].
 *
 * @return domain chore, including [ChoreSchedule] rebuilt from kind, period, and weekdays.
 */
fun ChoreEntity.toChore(): Chore {
    val weekdays = alignedWeekdays
        ?.split(',')
        ?.mapNotNull { it.trim().toIntOrNull()?.takeIf { value -> value in 1..7 } }
        ?.map(DayOfWeek::of)
        ?.toSet()
        .orEmpty()
        .ifEmpty { alignedWeekday?.let { setOf(DayOfWeek.of(it)) }.orEmpty() }
    return Chore(
        id = ChoreId(id),
        groupId = GroupId(groupId),
        code = code,
        name = name,
        schedule = ChoreSchedule(
            kind = ChoreScheduleKind.valueOf(scheduleKind),
            period = Duration.ofSeconds(periodSeconds),
            alignedWeekdays = weekdays,
        ),
        overdueAfterDays = overdueAfterDays,
        missPrice = missPrice,
        punishable = punishable,
        penaltyEnabled = penaltyEnabled,
        penaltyAmountCents = penaltyAmountCents,
        archived = archived,
    )
}

/**
 * Maps this chore to a [ChoreEntity].
 *
 * A domain id of `0` is stored as `0` so JPA can generate a new key.
 *
 * @return persistable row.
 */
fun Chore.toEntity() = ChoreEntity(
    id = if (id.value == 0L) 0 else id.value,
    groupId = groupId.value,
    code = code,
    name = name,
    scheduleKind = schedule.kind.name,
    periodSeconds = schedule.period.seconds,
    alignedWeekday = schedule.alignedWeekday?.value,
    alignedWeekdays = schedule.alignedWeekdays
        .sortedBy { it.value }
        .joinToString(",") { it.value.toString() }
        .ifEmpty { null },
    overdueAfterDays = overdueAfterDays,
    missPrice = missPrice,
    punishable = punishable,
    penaltyEnabled = penaltyEnabled,
    penaltyAmountCents = penaltyAmountCents,
    archived = archived,
)
