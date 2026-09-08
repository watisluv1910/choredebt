package tk.vhhg.choredebt.model

import java.time.LocalDate
import java.time.ZoneId

/**
 * Represents group-wide chore reminder and penalty settings.
 *
 * Automatic fines default to off (`penaltyEnabled = false`); the daily job
 * also requires each [Chore] to enable penalties. `reminderHour` must
 * be `0..23`. Other fields:
 *
 * - `zoneId` – group local zone; default `Europe/Moscow`.
 * - `reminderHour` – local hour when the daily reminder may fire; default `9`.
 * - `telegramGroupChatId` – optional Telegram group chat for shared reminders.
 * - `lastReminderLocalDate` – last local date a reminder batch was sent; `null` if never.
 *
 */
data class GroupChoreSettings(
    val groupId: GroupId,
    val zoneId: ZoneId = ZoneId.of("Europe/Moscow"),
    val reminderHour: Int = 9,
    val telegramGroupChatId: Long? = null,
    val penaltyEnabled: Boolean = false,
    val lastReminderLocalDate: LocalDate? = null,
) {
    init {
        require(reminderHour in 0..23) { "Reminder hour must be 0..23" }
    }
}
