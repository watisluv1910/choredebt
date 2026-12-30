package tk.vhhg.choredebt.service.chore

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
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
import tk.vhhg.choredebt.port.TelegramIdentityRepository
import tk.vhhg.choredebt.service.PushFormatter
import java.time.Clock

/**
 * One group's daily chore pass under a `FOR UPDATE SKIP LOCKED` row lock.
 *
 * Runs in a new transaction so a second worker cannot process the same group.
 * Callers persist `lastReminderLocalDate` here and deliver Telegram **after**
 * this method returns (lock released).
 */
@Service
class ProcessOneGroupDailyJobService(
    private val settingsRepository: GroupChoreSettingsRepository,
    private val choreRepository: ChoreRepository,
    private val eventRepository: ChoreEventRepository,
    private val personRepository: PersonRepository,
    private val telegramIdentityRepository: TelegramIdentityRepository,
    private val assignDueChoresService: AssignDueChoresService,
    private val incrementMissedDaysService: IncrementMissedDaysService,
    private val evaluateChorePenaltiesService: EvaluateChorePenaltiesService,
    private val clock: Clock,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Assign, increment missed days, optionally fine, and claim today's reminder.
     *
     * @param groupId group whose `group_chore_settings` row is locked.
     *
     * @return a batch to deliver after commit, or `null` when skipped or already claimed.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    operator fun invoke(groupId: GroupId): ChoreReminderBatch? {
        LogContext.setGroup(groupId)
        try {
            val settings = settingsRepository.lockForUpdateSkipLocked(groupId) ?: run {
                log.debug(AppMarkers.JOB) { "skip skip-locked group=${groupId.value}" }
                return null
            }
            val assigned = assignDueChoresService(groupId)
            val missed = incrementMissedDaysService(groupId)

            val now = clock.instant()
            val zoned = now.atZone(settings.zoneId)
            val today = zoned.toLocalDate()

            if (settings.lastReminderLocalDate == today) {
                log.debug(AppMarkers.JOB) {
                    "skip already reminded assigned=$assigned missed=$missed"
                }
                return null
            }
            if (zoned.hour < settings.reminderHour) {
                log.debug(AppMarkers.JOB) {
                    "skip before reminderHour hour=${zoned.hour} reminderHour=${settings.reminderHour} assigned=$assigned missed=$missed"
                }
                return null
            }

            val open = openItems(groupId)
            log.debug(AppMarkers.JOB) { "open-item counts open=${open.size}" }

            val withTelegram = open.groupBy { telegramIdentityRepository.findTelegramUserId(it.assignedPerson.id) }
            val personal = withTelegram
                .filterKeys { it != null }
                .mapKeys { it.key!! }
                .mapValues { (_, items) -> ChoreReminderFormatter.todoMessage(items, settings.zoneId) }
                .filterValues { it != null }
                .mapValues { it.value!! }

            val groupItems = withTelegram[null].orEmpty()
            val catalog = choreRepository.listByGroup(groupId).map { it.id }.toSet()
            val inactive = personRepository.getPeopleInGroup(groupId)
                .filter { person ->
                    val rows = choreRepository.listResponsibilitiesForPerson(groupId, person.id)
                        .filter { it.choreId in catalog }
                    rows.isNotEmpty() && rows.none { it.active }
                }.map { it.name }

            val penaltiesEnabled = settings.penaltyEnabled
            val penalties = if (penaltiesEnabled) evaluateChorePenaltiesService(groupId) else 0

            settingsRepository.save(settings.copy(lastReminderLocalDate = today))
            log.info(AppMarkers.JOB) {
                "group claimed assigned=$assigned missed=$missed penalties=$penalties open=${open.size} personal=${personal.size}"
            }
            return ChoreReminderBatch(
                groupId = groupId,
                groupChatId = settings.telegramGroupChatId,
                groupTodo = ChoreReminderFormatter.todoMessage(groupItems, settings.zoneId),
                personalTodos = personal,
                overdueMessage = ChoreReminderFormatter.overdueMessage(open, settings.zoneId, penaltiesEnabled),
                inactiveMessage = ChoreReminderFormatter.inactiveMessage(inactive),
                pushReminders = open.groupBy { it.assignedPerson.id }
                    .mapValues { (_, items) -> PushFormatter.reminder(items) },
            )
        } finally {
            LogContext.clear()
        }
    }

    private fun openItems(groupId: GroupId): List<OpenChoreItem> {
        val now = clock.instant()
        return eventRepository.listOpen(groupId).mapNotNull { event ->
            val chore = choreRepository.find(event.choreId) ?: return@mapNotNull null
            if (chore.archived) return@mapNotNull null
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
