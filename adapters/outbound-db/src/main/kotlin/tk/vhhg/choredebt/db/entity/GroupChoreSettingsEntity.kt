package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import tk.vhhg.choredebt.model.GroupChoreSettings
import tk.vhhg.choredebt.model.GroupId
import java.time.LocalDate
import java.time.ZoneId

/**
 * JPA mapping of [GroupChoreSettings] onto `group_chore_settings`.
 *
 * One row per group (`group_id` is the primary key): timezone, reminder
 * hour, optional Telegram group chat, group-level penalty flag, and the last
 * local date a reminder was sent.
 *
 */
@Entity
@Table(name = "group_chore_settings")
class GroupChoreSettingsEntity(
    @Id
    @Column(name = "group_id")
    val groupId: Int,

    @Column(name = "timezone", nullable = false)
    val timezone: String = "Europe/Moscow",

    @Column(name = "reminder_hour", nullable = false)
    val reminderHour: Int = 9,

    @Column(name = "telegram_group_chat_id")
    val telegramGroupChatId: Long? = null,

    @Column(name = "penalty_enabled", nullable = false)
    val penaltyEnabled: Boolean = false,

    @Column(name = "last_reminder_local_date")
    val lastReminderLocalDate: LocalDate? = null,
)

/**
 * Maps this row to [GroupChoreSettings].
 *
 * @return domain settings with `timezone` parsed as [ZoneId].
 */
fun GroupChoreSettingsEntity.toDomain() = GroupChoreSettings(
    groupId = GroupId(groupId),
    zoneId = ZoneId.of(timezone),
    reminderHour = reminderHour,
    telegramGroupChatId = telegramGroupChatId,
    penaltyEnabled = penaltyEnabled,
    lastReminderLocalDate = lastReminderLocalDate,
)

/**
 * Maps this settings object to a [GroupChoreSettingsEntity].
 *
 * @return persistable row; [ZoneId.getId] is stored as `timezone`.
 */
fun GroupChoreSettings.toEntity() = GroupChoreSettingsEntity(
    groupId = groupId.value,
    timezone = zoneId.id,
    reminderHour = reminderHour,
    telegramGroupChatId = telegramGroupChatId,
    penaltyEnabled = penaltyEnabled,
    lastReminderLocalDate = lastReminderLocalDate,
)
