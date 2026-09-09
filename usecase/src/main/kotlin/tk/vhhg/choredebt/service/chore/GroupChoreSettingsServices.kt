package tk.vhhg.choredebt.service.chore

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.GroupChoreSettings
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.GroupChoreSettingsRepository
import tk.vhhg.choredebt.port.PersonRepository
import java.time.ZoneId

/**
 * Draft values for updating [GroupChoreSettings].
 *
 * @param zoneId              timezone used for reminder hour and local calendar dates.
 * @param reminderHour        local hour (`0..23`) when the daily job may send reminders.
 * @param telegramGroupChatId optional group chat that receives shared reminder copy.
 * @param penaltyEnabled      group-level flag for automatic fines; amounts are cents.
 */
data class GroupChoreSettingsDraft(
    val zoneId: ZoneId,
    val reminderHour: Int,
    val telegramGroupChatId: Long?,
    val penaltyEnabled: Boolean,
)

/**
 * Application service that loads chore settings for the actor's group, creating defaults if needed.
 */
@Service
class GetGroupChoreSettingsService(
    private val settingsRepository: GroupChoreSettingsRepository,
    private val personRepository: PersonRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Return the group's [GroupChoreSettings], creating a row when none exists.
     *
     * @param actor member whose group settings are requested.
     *
     * @return settings, or `null` if the actor has no group.
     */
    @Transactional
    operator fun invoke(actor: PersonId): GroupChoreSettings? {
        val groupId = personRepository[actor]?.groupId ?: return null
        LogContext.setGroup(groupId)
        val settings = settingsRepository.getOrCreate(groupId)
        log.debug(AppMarkers.SETTINGS) {
            "settings loaded actor=${actor.value} reminderHour=${settings.reminderHour} penalty=${settings.penaltyEnabled}"
        }
        return settings
    }
}

/**
 * Application service that updates chore reminder and penalty settings for a group.
 */
@Service
class UpdateGroupChoreSettingsService(
    private val settingsRepository: GroupChoreSettingsRepository,
    private val personRepository: PersonRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Replace timezone, reminder hour, group chat id, and the group penalty flag.
     *
     * Does not change [GroupChoreSettings.lastReminderLocalDate].
     * Automatic fines still require each chore's own flags as well; amounts are cents.
     *
     * @param actor member whose group settings are updated.
     * @param draft fields to copy onto the stored settings.
     *
     * @return saved settings, or `null` if the actor has no group.
     */
    @Transactional
    operator fun invoke(actor: PersonId, draft: GroupChoreSettingsDraft): GroupChoreSettings? {
        val groupId = personRepository[actor]?.groupId ?: return null
        LogContext.setGroup(groupId)
        val current = settingsRepository.getOrCreate(groupId)
        val saved = settingsRepository.save(
            current.copy(
                zoneId = draft.zoneId,
                reminderHour = draft.reminderHour,
                telegramGroupChatId = draft.telegramGroupChatId,
                penaltyEnabled = draft.penaltyEnabled,
            )
        )
        log.info(AppMarkers.SETTINGS) {
            "settings saved actor=${actor.value} reminderHour=${draft.reminderHour} penalty=${draft.penaltyEnabled} zone=${draft.zoneId.id}"
        }
        return saved
    }
}
