package tk.vhhg.choredebt.service

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.GroupInvitation
import tk.vhhg.choredebt.model.JoinGroupResult
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.GroupInvitationRepository
import tk.vhhg.choredebt.port.GroupMembersChangedPort
import tk.vhhg.choredebt.port.NoOpGroupMembersChangedPort
import tk.vhhg.choredebt.port.NoOpPushDeliveryPort
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.PushDeliveryPort
import tk.vhhg.choredebt.service.chore.ArchiveChoreService
import java.time.Clock

/**
 * Application service that issues the invitation of the actor's group.
 */
@Service
class IssueGroupInvitationService(
    private val invitationRepository: GroupInvitationRepository,
    private val personRepository: PersonRepository,
    private val clock: Clock,
    private val liveUpdates: GroupMembersChangedPort = NoOpGroupMembersChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Replace the group's invitation, so the previous link stops working.
     *
     * Live-update listeners are notified only after a successful commit.
     *
     * @param personId member who asks for a new link.
     *
     * @return the new invitation, or `null` if the person has no group.
     */
    @Transactional
    operator fun invoke(personId: PersonId): GroupInvitation? {
        val groupId = personRepository[personId]?.groupId ?: return null
        LogContext.setGroup(groupId)
        val invitation = invitationRepository.issue(groupId, personId, clock.instant())
        notifyGroupMembersChanged(liveUpdates, groupId, refreshSplitter = false)
        log.info(AppMarkers.AUTH) { "invitation issued person=${personId.value} group=${groupId.value}" }
        return invitation
    }

    /**
     * Return the group's valid invitation, issuing one when none exists.
     *
     * @param personId member who wants to see the link.
     *
     * @return current invitation, or `null` if the person has no group.
     */
    @Transactional
    fun current(personId: PersonId): GroupInvitation? {
        val groupId = personRepository[personId]?.groupId ?: return null
        LogContext.setGroup(groupId)
        val now = clock.instant()
        return invitationRepository.findByGroup(groupId, now)
            ?: invitationRepository.issueIfAbsent(groupId, personId, now)
    }
}

/**
 * Application service that shows who invites before anybody joins.
 */
@Service
class PreviewGroupInvitationService(
    private val invitationRepository: GroupInvitationRepository,
    private val personRepository: PersonRepository,
    private val clock: Clock,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Find the member who created an invitation.
     *
     * @param token unguessable part of the link.
     *
     * @return inviting member, or `null` if the invitation is not valid.
     */
    @Transactional
    operator fun invoke(token: String): Person? {
        val inviter = invitationRepository.findByToken(token, clock.instant())
            ?.let { personRepository[it.createdBy] }
        log.debug(AppMarkers.AUTH) { "invitation preview valid=${inviter != null}" }
        return inviter
    }
}

/**
 * Application service that moves a person to the group they were invited to.
 */
@Service
class JoinGroupService(
    private val invitationRepository: GroupInvitationRepository,
    private val personRepository: PersonRepository,
    private val choreRepository: ChoreRepository,
    private val archiveChoreService: ArchiveChoreService,
    private val clock: Clock,
    private val liveUpdates: GroupMembersChangedPort = NoOpGroupMembersChangedPort,
    private val push: PushDeliveryPort = NoOpPushDeliveryPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Accept an invitation.
     *
     * Only a person who is alone in their group can move: debts and chores are
     * shared, so leaving other people would break their balances. The left group
     * is empty afterwards, so its chores are archived and its invitation is
     * removed. Both groups are locked: somebody may be accepting an invitation
     * to the left group at the same moment. Live-update listeners and devices of
     * the new neighbours are notified only after a successful commit.
     *
     * @param personId person who accepts.
     * @param token    unguessable part of the link.
     *
     * @return what happened (see [JoinGroupResult]).
     */
    @Transactional
    operator fun invoke(personId: PersonId, token: String): JoinGroupResult {
        val person = personRepository[personId]
        val invitation = invitationRepository.findByToken(token, clock.instant())
        if (person == null || invitation == null) {
            log.warn(AppMarkers.AUTH) { "join rejected: invitation is not valid person=${personId.value}" }
            return JoinGroupResult.InvitationInvalid
        }
        if (person.groupId == invitation.groupId) return JoinGroupResult.AlreadyMember
        personRepository.lockMembers(setOf(person.groupId, invitation.groupId))
        if (invitationRepository.findByToken(token, clock.instant()) == null) {
            log.warn(AppMarkers.AUTH) { "join rejected: invitation was revoked person=${personId.value}" }
            return JoinGroupResult.InvitationInvalid
        }
        if (personRepository.getPeopleInGroup(person.groupId).map { it.id } != listOf(personId)) {
            log.warn(AppMarkers.AUTH) { "join rejected: group is not empty person=${personId.value}" }
            return JoinGroupResult.GroupNotEmpty
        }

        choreRepository.listByGroup(person.groupId).forEach { archiveChoreService(personId, it.id) }
        invitationRepository.revoke(person.groupId)
        val neighbours = personRepository.getPeopleInGroup(invitation.groupId).map { it.id }
        personRepository.moveToGroup(personId, invitation.groupId)
        LogContext.setGroup(invitation.groupId)
        notifyGroupMembersChanged(liveUpdates, invitation.groupId, refreshSplitter = true)
        pushAfterCommit(push, neighbours, PushFormatter.memberJoined(person))
        log.info(AppMarkers.AUTH) {
            "joined person=${personId.value} from=${person.groupId.value} group=${invitation.groupId.value}"
        }
        return JoinGroupResult.Joined(invitation.groupId)
    }
}
