package tk.vhhg.choredebt.service.chore

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreEvent
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreRules
import tk.vhhg.choredebt.model.ChoreScheduleKind
import tk.vhhg.choredebt.model.FairnessCandidate
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AssigneePicker
import tk.vhhg.choredebt.port.ChoreEventRepository
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.GroupChoreSettingsRepository
import tk.vhhg.choredebt.port.GroupChoresChangedPort
import tk.vhhg.choredebt.port.LowestScoreThenFirstPicker
import tk.vhhg.choredebt.port.NoOpGroupChoresChangedPort
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.notifyGroupChoresChanged
import java.time.Clock
import java.time.Instant

/**
 * Application service that opens new [ChoreEvent]s for chores that are due.
 *
 * The assignee is chosen by [AssigneePicker] from active [FairnessCandidate]s
 * (completion count, missed days, and miss price). Production uses
 * [tk.vhhg.choredebt.service.RandomTiedAssigneePicker]; the default constructor
 * falls back to [LowestScoreThenFirstPicker].
 *
 */
@Service
class AssignDueChoresService(
    private val choreRepository: ChoreRepository,
    private val eventRepository: ChoreEventRepository,
    private val settingsRepository: GroupChoreSettingsRepository,
    private val picker: AssigneePicker = LowestScoreThenFirstPicker,
    private val clock: Clock,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Assign every due, non-archived chore in the group that has no open event.
     *
     * Live-update listeners are notified only after a successful commit, and only when at least
     * one event is created.
     *
     * @param groupId group whose catalog should be scanned.
     *
     * @return number of events created.
     */
    @Transactional
    operator fun invoke(groupId: GroupId): Int {
        val now = clock.instant()
        val zone = settingsRepository.getOrCreate(groupId).zoneId
        var created = 0
        for (chore in choreRepository.listByGroup(groupId)) {
            if (assignIfDue(chore, now, zone) != null) created++
        }
        if (created > 0) notifyGroupChoresChanged(liveUpdates, groupId)
        log.debug(AppMarkers.JOB) { "assign due group=${groupId.value} created=$created" }
        return created
    }

    /**
     * Open an event for `chore` when it is due and has no current assignee.
     *
     * [ChoreScheduleKind.CONTINUOUS] chores are always due when idle.
     * Interval chores use [ChoreRules.isIntervalDue]. Weekday-aligned chores
     * become due at the latest selected weekday boundary and use it as `assignedAt`.
     *
     * @param chore chore to consider.
     * @param now   clock instant used for due checks.
     * @param zone  group timezone used when aligning weekdays.
     *
     * @return the inserted event, or `null` if the chore is missing, archived, already open, not due, or has no eligible assignee.
     */
    internal fun assignIfDue(chore: Chore, now: Instant, zone: java.time.ZoneId): ChoreEvent? {
        val locked = choreRepository.lock(chore.id) ?: return null
        if (locked.archived || eventRepository.findOpen(chore.id) != null) return null
        var assignedAt = now
        val due = when (chore.schedule.kind) {
            ChoreScheduleKind.CONTINUOUS -> true
            ChoreScheduleKind.INTERVAL -> ChoreRules.isIntervalDue(
                eventRepository.latestEventAt(chore.id),
                chore.schedule.period,
                now,
            )
            ChoreScheduleKind.WEEKDAY_ALIGNED -> {
                assignedAt = ChoreRules.alignToLatestWeekday(
                    now,
                    zone,
                    chore.schedule.alignedWeekdays,
                )
                eventRepository.latestEventAt(chore.id)?.isBefore(assignedAt) != false
            }
        }
        if (!due) return null
        val assignee = pickAssignee(chore.id) ?: return null
        return eventRepository.insert(
            ChoreEvent(
                id = ChoreEventId(0),
                choreId = chore.id,
                groupId = chore.groupId,
                assignedPersonId = assignee,
                assignedAt = assignedAt,
            )
        )
    }

    /**
     * Pick an active responsible person using the fairness score and [AssigneePicker].
     *
     * Each candidate's score is `doneCount - daysMissed / missPrice`; the picker prefers
     * the lowest score (fewer completions, more missed days).
     *
     * @param choreId chore whose active roster is considered.
     *
     * @return chosen person, or `null` if the chore is missing or has no active candidates.
     */
    internal fun pickAssignee(choreId: ChoreId): PersonId? {
        val chore = choreRepository.find(choreId) ?: return null
        val candidates = choreRepository.listResponsibilities(choreId)
            .filter { it.active }
            .map { row ->
                FairnessCandidate(
                    personId = row.personId,
                    doneCount = eventRepository.completionCount(choreId, row.personId),
                    daysMissed = row.daysMissed,
                    missPrice = chore.missPrice,
                )
            }
        return picker.pick(candidates)
    }
}

/**
 * Application service that lets a group member take an open chore event.
 */
@Service
class TakeChoreEventService(
    private val eventRepository: ChoreEventRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {
    private val log = KotlinLogging.logger {}
    /**
     * Reassign an open event to `actor` and record `takenBy`.
     *
     * Live-update listeners are notified only after a successful commit.
     *
     * @param actor   person taking the chore.
     * @param eventId open event to claim.
     *
     * @return the updated event, or `null` if it is missing, closed, or in another group.
     */
    @Transactional
    operator fun invoke(actor: PersonId, eventId: ChoreEventId): ChoreEvent? {
        return invoke(actor, listOf(eventId)).firstOrNull()
    }

    /**
     * Reassign multiple open events to `actor`, notifying listeners once.
     *
     * Each event is locked before it is checked, so a completion that commits
     * first is not overwritten.
     *
     * @param actor person taking the chores.
     * @param eventIds selected open event ids.
     *
     * @return successfully reassigned events.
     */
    @Transactional
    operator fun invoke(actor: PersonId, eventIds: List<ChoreEventId>): List<ChoreEvent> {
        val groupId = personRepository[actor]?.groupId ?: return emptyList()
        LogContext.setGroup(groupId)
        val updated = eventIds.distinct().sortedBy { it.value }.mapNotNull { eventId ->
            val event = eventRepository.lock(eventId) ?: return@mapNotNull null
            if (!event.isOpen || event.groupId != groupId) return@mapNotNull null
            eventRepository.update(event.copy(assignedPersonId = actor, takenBy = actor))
        }
        if (updated.isNotEmpty()) notifyGroupChoresChanged(liveUpdates, groupId)
        log.info(AppMarkers.CHORE) { "take events actor=${actor.value} taken=${updated.size}" }
        return updated
    }
}

/**
 * Application service that completes open chore events and may immediately reassign continuous chores.
 */
@Service
class CompleteChoreEventsService(
    private val choreRepository: ChoreRepository,
    private val eventRepository: ChoreEventRepository,
    private val assignDueChoresService: AssignDueChoresService,
    private val settingsRepository: GroupChoreSettingsRepository,
    private val personRepository: PersonRepository,
    private val clock: Clock,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Complete each distinct open event in `eventIds` as `actor`.
     *
     * Stores completion time, `completedBy`, sets the assignee to the actor, and records
     * [ChoreRules.lateSeconds]. Non-archived [ChoreScheduleKind.CONTINUOUS] chores
     * are offered to [AssignDueChoresService.assignIfDue] immediately.
     * Live-update listeners are notified only after a successful commit when any event completed.
     *
     * @param actor    person completing the chores.
     * @param eventIds open events to complete; unknown, closed, or foreign ids are skipped.
     *
     * @return completed events, or an empty list if `eventIds` is empty or the actor has no group.
     */
    @Transactional
    operator fun invoke(actor: PersonId, eventIds: List<ChoreEventId>): List<ChoreEvent> {
        if (eventIds.isEmpty()) return emptyList()
        val groupId = personRepository[actor]?.groupId ?: return emptyList()
        LogContext.setGroup(groupId)
        val now = clock.instant()
        val zone = settingsRepository.getOrCreate(groupId).zoneId
        val completed = mutableListOf<ChoreEvent>()
        for (eventId in eventIds.distinct().sortedBy { it.value }) {
            val event = eventRepository.lock(eventId) ?: continue
            if (!event.isOpen || event.groupId != groupId) continue
            val done = eventRepository.update(
                event.copy(
                    completedAt = now,
                    completedBy = actor,
                    assignedPersonId = actor,
                    lateSeconds = ChoreRules.lateSeconds(event.assignedAt, now),
                )
            )
            completed += done
            val chore = choreRepository.find(event.choreId)
            if (chore?.schedule?.kind == ChoreScheduleKind.CONTINUOUS && !chore.archived) {
                assignDueChoresService.assignIfDue(chore, now, zone)
            }
        }
        if (completed.isNotEmpty()) notifyGroupChoresChanged(liveUpdates, groupId)
        log.info(AppMarkers.CHORE) { "complete events actor=${actor.value} completed=${completed.size}" }
        return completed
    }

    /**
     * Complete the open event of the chore identified by `code` in the actor's group.
     *
     * @param actor person completing the chore.
     * @param code  chore code unique within the group.
     *
     * @return the completed event, or `null` if the chore or its open event is missing.
     */
    @Transactional
    fun completeByCode(actor: PersonId, code: String): ChoreEvent? {
        val groupId = personRepository[actor]?.groupId ?: return null
        val chore = choreRepository.findByCode(groupId, code) ?: return null
        val open = eventRepository.findOpen(chore.id) ?: return null
        return invoke(actor, listOf(open.id)).firstOrNull()
    }
}
