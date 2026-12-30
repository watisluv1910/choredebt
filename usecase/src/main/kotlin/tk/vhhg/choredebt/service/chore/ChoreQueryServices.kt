package tk.vhhg.choredebt.service.chore

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreLeaderboardEntry
import tk.vhhg.choredebt.model.ChoreResponsibility
import tk.vhhg.choredebt.model.OpenChoreItem
import tk.vhhg.choredebt.model.PersonChoreStatus
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.ChoreRules
import tk.vhhg.choredebt.port.ChoreEventRepository
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.GroupChoresChangedPort
import tk.vhhg.choredebt.port.NoOpGroupChoresChangedPort
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.notifyGroupChoresChanged
import java.time.Clock

/**
 * Application service that lists chores in the actor's group.
 */
@Service
class GetChoreCatalogService(
    private val choreRepository: ChoreRepository,
    private val personRepository: PersonRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * List chores for the actor's group.
     *
     * @param actor           member whose group catalog is requested.
     * @param includeArchived when `true`, include archived chores; otherwise only active ones.
     *
     * @return matching chores, or an empty list if the actor has no group.
     */
    @Transactional
    operator fun invoke(actor: PersonId, includeArchived: Boolean = false): List<Chore> {
        val groupId = personRepository[actor]?.groupId ?: return emptyList()
        LogContext.setGroup(groupId)
        val chores = choreRepository.listByGroup(groupId, includeArchived)
        log.debug(AppMarkers.CHORE) {
            "catalog actor=${actor.value} includeArchived=$includeArchived count=${chores.size}"
        }
        return chores
    }
}

/**
 * Application service that lists open chore assignments with urgency for the actor's group.
 */
@Service
class GetOpenChoresService(
    private val choreRepository: ChoreRepository,
    private val eventRepository: ChoreEventRepository,
    private val personRepository: PersonRepository,
    private val clock: Clock,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Build [OpenChoreItem]s for every open event whose chore is not archived.
     *
     * Urgency comes from [ChoreRules.urgency]. Events with a missing chore or assignee are skipped.
     *
     * @param actor member whose group open list is requested.
     *
     * @return open items, or an empty list if the actor has no group.
     */
    @Transactional
    operator fun invoke(actor: PersonId): List<OpenChoreItem> {
        val groupId = personRepository[actor]?.groupId ?: return emptyList()
        LogContext.setGroup(groupId)
        val now = clock.instant()
        val items = eventRepository.listOpen(groupId).mapNotNull { event ->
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
        log.debug(AppMarkers.CHORE) { "open chores actor=${actor.value} count=${items.size}" }
        return items
    }
}

/**
 * Application service that loads the chore completion leaderboard for a group.
 */
@Service
class GetChoreLeaderboardService(
    private val eventRepository: ChoreEventRepository,
    private val personRepository: PersonRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * List [ChoreLeaderboardEntry] rows for the actor's group.
     *
     * @param actor member whose group leaderboard is requested.
     *
     * @return leaderboard entries, or an empty list if the actor has no group.
     */
    @Transactional
    operator fun invoke(actor: PersonId): List<ChoreLeaderboardEntry> {
        val groupId = personRepository[actor]?.groupId ?: return emptyList()
        LogContext.setGroup(groupId)
        val entries = eventRepository.leaderboard(groupId)
        log.debug(AppMarkers.CHORE) { "leaderboard actor=${actor.value} rows=${entries.size}" }
        return entries
    }
}

/**
 * Application service that reports whether each group member is active for chores.
 */
@Service
class GetPersonChoreStatusesService(
    private val personRepository: PersonRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Build a [PersonChoreStatus] for every member of the actor's group.
     *
     * The status comes from each person's persisted group-wide participation preference,
     * independently of whether they currently have responsibility rows.
     *
     * @param actor member whose group statuses are requested.
     *
     * @return one status per group member, or an empty list if the actor has no group.
     */
    @Transactional
    operator fun invoke(actor: PersonId): List<PersonChoreStatus> {
        val groupId = personRepository[actor]?.groupId ?: return emptyList()
        LogContext.setGroup(groupId)
        val statuses = personRepository.getPeopleInGroup(groupId).map { person ->
            PersonChoreStatus(person, person.choresActive)
        }
        log.debug(AppMarkers.SETTINGS) { "chore statuses actor=${actor.value} count=${statuses.size}" }
        return statuses
    }
}

/**
 * Application service that replaces who is responsible for a chore.
 */
@Service
class SetChoreResponsibilitiesService(
    private val choreRepository: ChoreRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Replace responsibility rows for `choreId` with `members`.
     *
     * Keys that are not in the group are ignored. Members omitted from the map are dropped.
     * Existing [ChoreResponsibility.daysMissed] and last increment dates are preserved.
     * A selected person who switched chores off gets a [paused][ChoreResponsibility.paused] row.
     * Live-update listeners are notified only after a successful commit.
     *
     * @param actor   person changing assignments.
     * @param choreId chore whose roster is replaced.
     * @param members map of group member id to whether that person is responsible for the chore.
     *
     * @return `true` if rows were replaced; `false` if the chore is missing or in another group.
     */
    @Transactional
    operator fun invoke(actor: PersonId, choreId: ChoreId, members: Map<PersonId, Boolean>): Boolean {
        val groupId = personRepository[actor]?.groupId ?: return false
        val chore = choreRepository.find(choreId) ?: return false
        if (chore.groupId != groupId) return false
        LogContext.setGroup(groupId)
        val existing = choreRepository.listResponsibilities(choreId).associateBy { it.personId }
        val people = personRepository.getPeopleInGroup(groupId).associateBy { it.id }
        val rows = members.mapNotNull { (personId, active) ->
            val person = people[personId] ?: return@mapNotNull null
            val prev = existing[personId]
            ChoreResponsibility(
                choreId = choreId,
                personId = personId,
                active = active && person.choresActive,
                daysMissed = prev?.daysMissed ?: 0,
                lastIncrementDate = prev?.lastIncrementDate,
                paused = active && !person.choresActive,
            )
        }

        choreRepository.replaceResponsibilities(choreId, rows)
        notifyGroupChoresChanged(liveUpdates, groupId)
        log.info(AppMarkers.CHORE) {
            "responsibilities replaced actor=${actor.value} chore=${choreId.value} rows=${rows.size}"
        }
        return true
    }
}

/**
 * Application service that lists who is responsible for each chore of the actor's group.
 */
@Service
class GetChoreResponsiblesService(
    private val choreRepository: ChoreRepository,
    private val personRepository: PersonRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Collect the roster of every non-archived chore, paused people included.
     *
     * @param actor member whose group is requested.
     *
     * @return people responsible for each chore, or an empty map if the actor has no group.
     */
    @Transactional
    operator fun invoke(actor: PersonId): Map<ChoreId, Set<PersonId>> {
        val groupId = personRepository[actor]?.groupId ?: return emptyMap()
        LogContext.setGroup(groupId)
        val responsibles = choreRepository.listByGroup(groupId).associate { chore ->
            chore.id to choreRepository.listResponsibilities(chore.id)
                .filter { it.responsible }
                .map { it.personId }
                .toSet()
        }
        log.debug(AppMarkers.CHORE) { "responsibles actor=${actor.value} chores=${responsibles.size}" }
        return responsibles
    }
}

/**
 * Application service that toggles the actor's own participation in every chore of their group.
 */
@Service
class SetPersonActiveForChoresService(
    private val choreRepository: ChoreRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Set whether `actor` takes part in the chores they are responsible for.
     *
     * Switching off pauses their responsibilities; switching on resumes exactly
     * those. Live-update listeners are notified only after a successful commit.
     *
     * @param actor  person changing their own participation.
     * @param active whether the person may receive assignments.
     *
     * @return `true` when the preference was saved; `false` if the actor is unknown.
     */
    @Transactional
    operator fun invoke(actor: PersonId, active: Boolean): Boolean {
        val groupId = personRepository[actor]?.groupId ?: return false
        LogContext.setGroup(groupId)
        if (!personRepository.setChoresActive(actor, active)) return false

        choreRepository.setPersonActive(groupId, actor, active)
        notifyGroupChoresChanged(liveUpdates, groupId)
        log.info(AppMarkers.SETTINGS) { "chores-active actor=${actor.value} active=$active" }
        return true
    }

    /**
     * Compatibility overload for adapters that previously supplied a target.
     * Cross-person changes are rejected.
     */
    operator fun invoke(actor: PersonId, target: PersonId, active: Boolean): Boolean {
        if (actor != target) {
            log.warn(AppMarkers.SETTINGS) {
                "chores-active rejected cross-person actor=${actor.value} target=${target.value}"
            }
            return false
        }
        return invoke(actor, active)
    }
}
