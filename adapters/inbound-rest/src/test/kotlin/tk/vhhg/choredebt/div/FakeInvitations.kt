package tk.vhhg.choredebt.div

import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.GroupInvitation
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.GroupInvitationRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.IssueGroupInvitationService
import java.time.Clock
import java.time.Instant

internal fun fakeInvitations(
    personRepo: PersonRepository,
    token: () -> String = { "token" },
) = IssueGroupInvitationService(
    object : GroupInvitationRepository {
        override fun findByGroup(groupId: GroupId, now: Instant) = issue(groupId, PersonId(1), now)
        override fun findByToken(token: String, now: Instant): GroupInvitation? = null
        override fun issue(groupId: GroupId, createdBy: PersonId, now: Instant) =
            GroupInvitation(token(), groupId, createdBy, now.plusSeconds(60))
        override fun issueIfAbsent(groupId: GroupId, createdBy: PersonId, now: Instant) =
            issue(groupId, createdBy, now)
        override fun revoke(groupId: GroupId) = Unit
    },
    personRepo,
    Clock.systemUTC(),
)
