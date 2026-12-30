package tk.vhhg.choredebt.service.chore

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreRules
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.ChoreEventRepository
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.GroupChoreSettingsRepository
import tk.vhhg.choredebt.port.GroupChoresChangedPort
import tk.vhhg.choredebt.port.NoOpGroupChoresChangedPort
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.notifyGroupChoresChanged

/**
 * Draft values for creating or updating a [Chore].
 *
 * A `null` optional field means the default when a chore is created and the
 * stored value when it is updated.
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
    val overdueAfterDays: Int? = null,
    val missPrice: Int? = null,
    val punishable: Boolean? = null,
    val penaltyEnabled: Boolean? = null,
    val penaltyAmountCents: Long? = null,
)

/**
 * Application service that creates a chore in the actor's group.
 */
@Service
class CreateChoreService(
    private val choreRepository: ChoreRepository,
    private val settingsRepository: GroupChoreSettingsRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Create a chore from `draft` when the code is unused in the group.
     *
     * A code that belongs to an archived chore brings that chore back with the
     * draft's fields and an empty roster, so completion history is kept. The
     * group also gets its settings row: the daily job visits only groups that
     * have one. Live-update listeners are notified only after a successful commit.
     *
     * @param actor person creating the chore.
     * @param draft catalog fields to persist.
     *
     * @return the created [Chore], or `null` if the actor has no group or another active chore has the code.
     */
    @Transactional
    operator fun invoke(actor: PersonId, draft: ChoreDraft): Chore? {
        val groupId = personRepository[actor]?.groupId ?: return null
        LogContext.setGroup(groupId)
        val existing = choreRepository.findByCode(groupId, draft.code)
        if (existing != null && !existing.archived) {
            log.warn(AppMarkers.CHORE) { "create chore code clash actor=${actor.value} code=${draft.code}" }
            return null
        }
        settingsRepository.getOrCreate(groupId)
        val chore = Chore(
            id = existing?.id ?: ChoreId(0),
            groupId = groupId,
            code = draft.code,
            name = draft.name.trim(),
            schedule = draft.schedule,
            overdueAfterDays = draft.overdueAfterDays ?: ChoreRules.DEFAULT_OVERDUE_DAYS,
            missPrice = draft.missPrice ?: ChoreRules.DEFAULT_MISS_PRICE,
            punishable = draft.punishable ?: true,
            penaltyEnabled = draft.penaltyEnabled ?: false,
            penaltyAmountCents = draft.penaltyAmountCents ?: ChoreRules.DEFAULT_PENALTY_CENTS,
        )
        val created = if (existing == null) {
            choreRepository.create(chore)
        } else {
            choreRepository.replaceResponsibilities(existing.id, emptyList())
            choreRepository.update(chore)
        }
        notifyGroupChoresChanged(liveUpdates, groupId)
        log.info(AppMarkers.CHORE) {
            "chore created actor=${actor.value} chore=${created.id.value} code=${created.code} restored=${existing != null}"
        }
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
     * Fields that are `null` in the draft keep their stored values. Rejects a
     * code that already belongs to a different chore in the same group.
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
                overdueAfterDays = draft.overdueAfterDays ?: existing.overdueAfterDays,
                missPrice = draft.missPrice ?: existing.missPrice,
                punishable = draft.punishable ?: existing.punishable,
                penaltyEnabled = draft.penaltyEnabled ?: existing.penaltyEnabled,
                penaltyAmountCents = draft.penaltyAmountCents ?: existing.penaltyAmountCents,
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
    private val eventRepository: ChoreEventRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Mark `choreId` as archived and drop its open assignment.
     *
     * Nobody can finish an assignment that left the board, so it must not
     * collect reminders, missed days, or fines. Live-update listeners are
     * notified only after a successful commit.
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
        // The assignment first, then its chore: completing takes the locks in this order.
        eventRepository.findOpen(choreId)?.let { eventRepository.lock(it.id) }
        choreRepository.update(existing.copy(archived = true))
        eventRepository.deleteOpen(choreId)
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
    private val eventRepository: ChoreEventRepository,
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
     * @param name    new display name; see [ChoreRules.isValidName].
     *
     * @return `true` if the name was stored; `false` if the name is blank or too long, the event or chore is missing, or the event belongs to another group.
     */
    @Transactional
    operator fun invoke(actor: PersonId, eventId: tk.vhhg.choredebt.model.ChoreEventId, name: String): Boolean {
        if (!ChoreRules.isValidName(name)) return false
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
