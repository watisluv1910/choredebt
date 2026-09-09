package tk.vhhg.choredebt.service.chore

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.GroupChoresChangedPort
import tk.vhhg.choredebt.port.NoOpGroupChoresChangedPort
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.notifyGroupChoresChanged

/**
 * Draft values for creating or updating a [Chore].
 *
 * @param code                unique short identifier within the group.
 * @param name                display name; stored trimmed.
 * @param schedule            recurrence used by assignment.
 * @param overdueAfterDays    age in days after which an open assignment is overdue.
 * @param missPrice           divisor used in the fairness score for missed days.
 * @param punishable          whether overdue copy and automatic fines may mention this chore.
 * @param penaltyEnabled      chore-level flag for automatic fines; amounts are cents.
 * @param penaltyAmountCents  fine in cents charged to the assignee when penalties apply.
 */
data class ChoreDraft(
    val code: String,
    val name: String,
    val schedule: ChoreSchedule,
    val overdueAfterDays: Int = tk.vhhg.choredebt.model.ChoreRules.DEFAULT_OVERDUE_DAYS,
    val missPrice: Int = tk.vhhg.choredebt.model.ChoreRules.DEFAULT_MISS_PRICE,
    val punishable: Boolean = true,
    val penaltyEnabled: Boolean = false,
    val penaltyAmountCents: Long = tk.vhhg.choredebt.model.ChoreRules.DEFAULT_PENALTY_CENTS,
)

/**
 * Application service that creates a chore in the actor's group.
 */
@Service
class CreateChoreService(
    private val choreRepository: ChoreRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Create a chore from `draft` when the code is unused in the group.
     *
     * Live-update listeners are notified only after a successful commit.
     *
     * @param actor person creating the chore.
     * @param draft catalog fields to persist.
     *
     * @return the created [Chore], or `null` if the actor has no group or the code already exists.
     */
    @Transactional
    operator fun invoke(actor: PersonId, draft: ChoreDraft): Chore? {
        val groupId = personRepository[actor]?.groupId ?: return null
        LogContext.setGroup(groupId)
        if (choreRepository.findByCode(groupId, draft.code) != null) {
            log.warn(AppMarkers.CHORE) { "create chore code clash actor=${actor.value} code=${draft.code}" }
            return null
        }
        val created = choreRepository.create(
            Chore(
                id = ChoreId(0),
                groupId = groupId,
                code = draft.code,
                name = draft.name.trim(),
                schedule = draft.schedule,
                overdueAfterDays = draft.overdueAfterDays,
                missPrice = draft.missPrice,
                punishable = draft.punishable,
                penaltyEnabled = draft.penaltyEnabled,
                penaltyAmountCents = draft.penaltyAmountCents,
            )
        )
        notifyGroupChoresChanged(liveUpdates, groupId)
        log.info(AppMarkers.CHORE) { "chore created actor=${actor.value} chore=${created.id.value} code=${created.code}" }
        return created
    }
}

/**
 * Application service that updates an existing chore in the actor's group.
 */
@Service
class UpdateChoreService(
    private val choreRepository: ChoreRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Replace catalog fields of `choreId` with `draft`.
     *
     * Rejects a code that already belongs to a different chore in the same group.
     * Live-update listeners are notified only after a successful commit.
     *
     * @param actor   person updating the chore.
     * @param choreId chore to update.
     * @param draft   new catalog fields.
     *
     * @return the updated [Chore], or `null` if the chore is missing, in another group, or the code clashes.
     */
    @Transactional
    operator fun invoke(actor: PersonId, choreId: ChoreId, draft: ChoreDraft): Chore? {
        val groupId = personRepository[actor]?.groupId ?: return null
        LogContext.setGroup(groupId)
        val existing = choreRepository.find(choreId) ?: return null
        if (existing.groupId != groupId) return null
        val clash = choreRepository.findByCode(groupId, draft.code)
        if (clash != null && clash.id != choreId) return null
        val updated = choreRepository.update(
            existing.copy(
                code = draft.code,
                name = draft.name.trim(),
                schedule = draft.schedule,
                overdueAfterDays = draft.overdueAfterDays,
                missPrice = draft.missPrice,
                punishable = draft.punishable,
                penaltyEnabled = draft.penaltyEnabled,
                penaltyAmountCents = draft.penaltyAmountCents,
            )
        )
        notifyGroupChoresChanged(liveUpdates, groupId)
        log.info(AppMarkers.CHORE) { "chore updated actor=${actor.value} chore=${choreId.value} code=${draft.code}" }
        return updated
    }
}

/**
 * Application service that archives a chore so it leaves the active catalog.
 */
@Service
class ArchiveChoreService(
    private val choreRepository: ChoreRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Mark `choreId` as archived.
     *
     * Live-update listeners are notified only after a successful commit.
     *
     * @param actor   person archiving the chore.
     * @param choreId chore to archive.
     *
     * @return `true` if the chore was archived; `false` if it is missing or in another group.
     */
    @Transactional
    operator fun invoke(actor: PersonId, choreId: ChoreId): Boolean {
        val groupId = personRepository[actor]?.groupId ?: return false
        val existing = choreRepository.find(choreId) ?: return false
        if (existing.groupId != groupId) return false
        LogContext.setGroup(groupId)
        choreRepository.update(existing.copy(archived = true))
        notifyGroupChoresChanged(liveUpdates, groupId)
        log.info(AppMarkers.CHORE) { "chore archived actor=${actor.value} chore=${choreId.value}" }
        return true
    }
}

/**
 * Application service that renames a chore through one of its events.
 */
@Service
class RenameChoreService(
    private val choreRepository: ChoreRepository,
    private val eventRepository: tk.vhhg.choredebt.port.ChoreEventRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Set the display name of the chore that owns `eventId`.
     *
     * Live-update listeners are notified only after a successful commit.
     *
     * @param actor   person renaming the chore.
     * @param eventId event used to resolve the chore.
     * @param name    new display name; blank values are rejected.
     *
     * @return `true` if the name was stored; `false` if the name is blank, the event or chore is missing, or the event belongs to another group.
     */
    @Transactional
    operator fun invoke(actor: PersonId, eventId: tk.vhhg.choredebt.model.ChoreEventId, name: String): Boolean {
        if (name.isBlank()) return false
        val groupId = personRepository[actor]?.groupId ?: return false
        LogContext.setGroup(groupId)
        val event = eventRepository.find(eventId) ?: return false
        if (event.groupId != groupId) return false
        val chore = choreRepository.find(event.choreId) ?: return false
        choreRepository.update(chore.copy(name = name.trim()))
        notifyGroupChoresChanged(liveUpdates, groupId)
        log.info(AppMarkers.CHORE) { "chore renamed actor=${actor.value} event=${eventId.value}" }
        return true
    }
}
