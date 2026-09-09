package tk.vhhg.choredebt.service.chore

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.ChoreReminderBatch
import tk.vhhg.choredebt.model.ChoreRules
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OpenChoreItem
import tk.vhhg.choredebt.port.ChoreEventRepository
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.GroupChoreSettingsRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.ReminderDeliveryPort
import tk.vhhg.choredebt.port.NoOpReminderDeliveryPort
import tk.vhhg.choredebt.port.TelegramIdentityRepository
import java.time.Clock

/**
 * Coordinates the once-per-day chore maintenance and reminder pass for every group.
 *
 * For each group's settings the job:
 *
 * - assigns due chores via [AssignDueChoresService];
 * - increments missed days via [IncrementMissedDaysService];
 * - after the local `reminderHour` on a day that has not been reminded yet,
 *   formats reminder copy with [ChoreReminderFormatter];
 * - evaluates automatic penalties via [EvaluateChorePenaltiesService] when the
 *   group penalty flag is on (chore flags and cent amounts still apply inside that service);
 * - delivers a [ChoreReminderBatch] and records `lastReminderLocalDate`.
 *
 */
@Service
class RunDailyChoreJobService(
    private val settingsRepository: GroupChoreSettingsRepository,
    private val choreRepository: ChoreRepository,
    private val eventRepository: ChoreEventRepository,
    private val personRepository: PersonRepository,
    private val telegramIdentityRepository: TelegramIdentityRepository,
    private val assignDueChoresService: AssignDueChoresService,
    private val incrementMissedDaysService: IncrementMissedDaysService,
    private val evaluateChorePenaltiesService: EvaluateChorePenaltiesService,
    private val clock: Clock,
    private val reminderDeliveryPort: ReminderDeliveryPort = NoOpReminderDeliveryPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Run assignment, missed-day increments, optional penalties, and reminder delivery for all groups.
     *
     * Assignment and missed-day updates always run. Reminder formatting, penalty evaluation, and
     * delivery happen at most once per local calendar day after `reminderHour`.
     * Personal todos go to Telegram-linked assignees; remaining open items go to the group chat.
     *
     * @return batches that were delivered this run (groups skipped as “already reminded” or “too early” are omitted).
     */
    @Transactional
    operator fun invoke(): List<ChoreReminderBatch> {
        val now = clock.instant()
        val batches = mutableListOf<ChoreReminderBatch>()
        val allSettings = settingsRepository.listAll()
        log.info(AppMarkers.JOB) { "daily job start groups=${allSettings.size}" }

        for (settings in allSettings) {
            LogContext.setGroup(settings.groupId)
            try {
                val assigned = assignDueChoresService(settings.groupId)
                val missed = incrementMissedDaysService(settings.groupId)

                val zoned = now.atZone(settings.zoneId)
                val today = zoned.toLocalDate()

                if (settings.lastReminderLocalDate == today) {
                    log.debug(AppMarkers.JOB) {
                        "skip already reminded assigned=$assigned missed=$missed"
                    }
                    continue
                }
                if (zoned.hour < settings.reminderHour) {
                    log.debug(AppMarkers.JOB) {
                        "skip before reminderHour hour=${zoned.hour} reminderHour=${settings.reminderHour} assigned=$assigned missed=$missed"
                    }
                    continue
                }

                val open = openItems(settings.groupId)
                log.debug(AppMarkers.JOB) { "open-item counts open=${open.size}" }

                val withTelegram = open.groupBy { telegramIdentityRepository.findTelegramUserId(it.assignedPerson.id) }
                val personal = withTelegram
                    .filterKeys { it != null }
                    .mapKeys { it.key!! }
                    .mapValues { (_, items) -> ChoreReminderFormatter.todoMessage(items, settings.zoneId) }
                    .filterValues { it != null }
                    .mapValues { it.value!! }

                val groupItems = withTelegram[null].orEmpty()
                val inactive = personRepository.getPeopleInGroup(settings.groupId)
                    .filter { person ->
                        val rows = choreRepository.listResponsibilitiesForPerson(settings.groupId, person.id)
                        rows.isNotEmpty() && rows.none { it.active }
                    }.map { it.name }

                val penaltiesEnabled = settings.penaltyEnabled
                val penalties = if (penaltiesEnabled) evaluateChorePenaltiesService(settings.groupId) else 0

                val batch = ChoreReminderBatch(
                    groupId = settings.groupId,
                    groupChatId = settings.telegramGroupChatId,
                    groupTodo = ChoreReminderFormatter.todoMessage(groupItems, settings.zoneId),
                    personalTodos = personal,
                    overdueMessage = ChoreReminderFormatter.overdueMessage(open, settings.zoneId, penaltiesEnabled),
                    inactiveMessage = ChoreReminderFormatter.inactiveMessage(inactive),
                )

                reminderDeliveryPort.deliver(batch)
                settingsRepository.save(settings.copy(lastReminderLocalDate = today))
                batches += batch
                log.info(AppMarkers.JOB) {
                    "group reminded assigned=$assigned missed=$missed penalties=$penalties open=${open.size} personal=${personal.size}"
                }
            } finally {
                LogContext.clear()
            }
        }

        log.info(AppMarkers.JOB) { "daily job done delivered=${batches.size}" }
        return batches
    }

    private fun openItems(groupId: GroupId): List<OpenChoreItem> {
        val now = clock.instant()
        return eventRepository.listOpen(groupId).mapNotNull { event ->
            val chore = choreRepository.find(event.choreId) ?: return@mapNotNull null
            val person = personRepository[event.assignedPersonId] ?: return@mapNotNull null
            OpenChoreItem(
                event = event,
                chore = chore,
                assignedPerson = person,
                urgency = ChoreRules.urgency(event.assignedAt, now, chore.overdueAfterDays),
            )
        }
    }
}
