package tk.vhhg.choredebt.service.chore

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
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
        return choreRepository.listByGroup(groupId, includeArchived)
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

/**
 * Application service that loads the chore completion leaderboard for a group.
 */
@Service
class GetChoreLeaderboardService(
    private val eventRepository: ChoreEventRepository,
    private val personRepository: PersonRepository,
) {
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
        return eventRepository.leaderboard(groupId)
    }
}

/**
 * Application service that reports whether each group member is active for chores.
 */
@Service
class GetPersonChoreStatusesService(
    private val personRepository: PersonRepository,
) {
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
        return personRepository.getPeopleInGroup(groupId).map { person ->
            PersonChoreStatus(person, person.choresActive)
        }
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
    /**
     * Replace responsibility rows for `choreId` with `members`.
     *
     * Keys that are not in the group are ignored. Members omitted from the map are dropped.
     * Existing [ChoreResponsibility.daysMissed] and last increment dates are preserved.
     * Live-update listeners are notified only after a successful commit.
     *
     * @param actor   person changing assignments.
     * @param choreId chore whose roster is replaced.
     * @param members map of group member id to whether that person is currently active for the chore.
     *
     * @return `true` if rows were replaced; `false` if the chore is missing or in another group.
     */
    @Transactional
    operator fun invoke(actor: PersonId, choreId: ChoreId, members: Map<PersonId, Boolean>): Boolean {
        val groupId = personRepository[actor]?.groupId ?: return false
        val chore = choreRepository.find(choreId) ?: return false
        if (chore.groupId != groupId) return false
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
            )
        }

        choreRepository.replaceResponsibilities(choreId, rows)
        notifyGroupChoresChanged(liveUpdates, groupId)
        return true
    }
}

/**
 * Application service that toggles the actor's own active flag on every chore in their group.
 */
@Service
class SetPersonActiveForChoresService(
    private val choreRepository: ChoreRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupChoresChangedPort = NoOpGroupChoresChangedPort,
) {
    /**
     * Set whether `actor` is active for all of their chore responsibilities in the group.
     *
     * Live-update listeners are notified only after a successful commit.
     *
     * @param actor  person changing their own active flags.
     * @param active new active value for every responsibility row.
     *
     * @return `true` when the preference was saved; `false` if the actor is unknown.
     */
    @Transactional
    operator fun invoke(actor: PersonId, active: Boolean): Boolean {
        val groupId = personRepository[actor]?.groupId ?: return false
        if (!personRepository.setChoresActive(actor, active)) return false

        choreRepository.setPersonActive(groupId, actor, active)
        notifyGroupChoresChanged(liveUpdates, groupId)
        return true
    }

    /**
     * Compatibility overload for adapters that previously supplied a target.
     * Cross-person changes are rejected.
     */
    operator fun invoke(actor: PersonId, target: PersonId, active: Boolean): Boolean {
        if (actor != target) return false
        return invoke(actor, active)
    }
}
