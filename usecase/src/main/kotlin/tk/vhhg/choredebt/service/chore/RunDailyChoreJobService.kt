package tk.vhhg.choredebt.service.chore

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.ChoreReminderBatch
import tk.vhhg.choredebt.port.GroupChoreSettingsRepository
import tk.vhhg.choredebt.port.NoOpPushDeliveryPort
import tk.vhhg.choredebt.port.NoOpReminderDeliveryPort
import tk.vhhg.choredebt.port.PushDeliveryPort
import tk.vhhg.choredebt.port.ReminderDeliveryPort

/**
 * Coordinates the once-per-day chore maintenance and reminder pass for every group.
 *
 * Each group runs in its own transaction via [ProcessOneGroupDailyJobService]
 * (`FOR UPDATE SKIP LOCKED`). Reminder delivery happens **after** that
 * transaction commits and `lastReminderLocalDate` is claimed, so a Telegram
 * failure cannot cause a second send the same day. Notifications on devices do
 * not depend on Telegram.
 */
@Service
class RunDailyChoreJobService(
    private val settingsRepository: GroupChoreSettingsRepository,
    private val processOneGroupDailyJobService: ProcessOneGroupDailyJobService,
    private val reminderDeliveryPort: ReminderDeliveryPort = NoOpReminderDeliveryPort,
    private val push: PushDeliveryPort = NoOpPushDeliveryPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Run assignment, missed-day increments, optional penalties, and reminder delivery for all groups.
     *
     * Assignment and missed-day updates always run when the group row can be locked.
     * Reminder formatting, penalty evaluation, and delivery happen at most once per
     * local calendar day after `reminderHour`.
     *
     * @return batches that were claimed this run (delivery errors are logged and skipped).
     */
    operator fun invoke(): List<ChoreReminderBatch> {
        val groupIds = settingsRepository.listGroupIds()
        log.info(AppMarkers.JOB) { "daily job start groups=${groupIds.size}" }
        val batches = mutableListOf<ChoreReminderBatch>()
        for (groupId in groupIds) {
            val batch = processOneGroupDailyJobService(groupId) ?: continue
            batch.pushReminders.forEach { (personId, message) -> push.deliver(listOf(personId), message) }
            try {
                reminderDeliveryPort.deliver(batch)
                batches += batch
                log.info(AppMarkers.JOB) { "group reminded group=${groupId.value}" }
            } catch (error: Exception) {
                log.warn(AppMarkers.JOB, error) {
                    "reminder delivery failed group=${groupId.value}; day already claimed"
                }
            }
        }
        log.info(AppMarkers.JOB) { "daily job done delivered=${batches.size}" }
        return batches
    }
}
