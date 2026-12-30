package tk.vhhg.choredebt.service

import tk.vhhg.choredebt.model.ChoreResponsibility
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.GroupInvitation
import tk.vhhg.choredebt.model.JoinGroupResult
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.GroupInvitationRepository
import tk.vhhg.choredebt.port.GroupMembersChangedPort
import tk.vhhg.choredebt.port.LowestScoreThenFirstPicker
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.chore.ArchiveChoreService
import tk.vhhg.choredebt.service.chore.AssignDueChoresService
import tk.vhhg.choredebt.service.chore.ChoreDraft
import tk.vhhg.choredebt.service.chore.CreateChoreService
import tk.vhhg.choredebt.service.chore.MockChoreEventRepository
import tk.vhhg.choredebt.service.chore.MockChoreRepository
import tk.vhhg.choredebt.service.chore.MockGroupChoreSettingsRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupInvitationServicesTest {

    private val now = Instant.parse("2026-01-10T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val people = InMemoryPeople(
        person(1, "Алиса", 1),
        person(2, "Боб", 1),
        person(3, "Вера", 2),
        person(4, "Гена", 3),
        person(5, "Дима", 3),
    )
    private val invitations = InMemoryInvitations()
    private val chores = MockChoreRepository()
    private val events = MockChoreEventRepository()
    private val settings = MockGroupChoreSettingsRepository()
    private val changes = mutableListOf<Pair<GroupId, Boolean>>()
    private val liveUpdates = GroupMembersChangedPort { groupId, refresh -> changes += groupId to refresh }

    private val issue = IssueGroupInvitationService(invitations, people, clock, liveUpdates)
    private val preview = PreviewGroupInvitationService(invitations, people, clock)
    private val push = RecordingPushDeliveryPort()
    private val join = JoinGroupService(
        invitations, people, chores, ArchiveChoreService(chores, events, people), clock, liveUpdates, push,
    )

    @Test
    fun currentInvitationIsStableUntilReplaced() {
        val first = issue.current(PersonId(1))
        assertEquals(first, issue.current(PersonId(2)))
        assertTrue(changes.isEmpty())

        val second = issue(PersonId(2))
        assertNotEquals(first?.token, second?.token)
        assertNull(preview(first!!.token))
        assertEquals("Боб", preview(second!!.token)?.name)
        assertEquals(listOf(GroupId(1) to false), changes)
    }

    @Test
    fun expiredInvitationIsReissuedAndCannotBeUsed() {
        invitations.rows[GroupId(1)] = GroupInvitation("old", GroupId(1), PersonId(1), now)
        assertNull(preview("old"))
        assertEquals(JoinGroupResult.InvitationInvalid, join(PersonId(3), "old"))
        assertNotEquals("old", issue.current(PersonId(1))?.token)
    }

    @Test
    fun invitationWorksForSeveralPeople() {
        val token = issue.current(PersonId(1))!!.token
        people.add(person(6, "Ева", 4))

        assertEquals(JoinGroupResult.Joined(GroupId(1)), join(PersonId(3), token))
        assertEquals(JoinGroupResult.Joined(GroupId(1)), join(PersonId(6), token))

        assertEquals(4, people.getPeopleInGroup(GroupId(1)).size)
        assertEquals(listOf(GroupId(1) to true, GroupId(1) to true), changes)
        assertEquals(listOf(1, 2, 1, 2, 3).map(::PersonId), push.recipients)
        assertEquals(JoinGroupResult.AlreadyMember, join(PersonId(3), token))
    }

    @Test
    fun personWithNeighboursCannotLeaveThem() {
        val token = issue.current(PersonId(1))!!.token
        assertEquals(JoinGroupResult.GroupNotEmpty, join(PersonId(4), token))
        assertEquals(GroupId(3), people[PersonId(4)]?.groupId)
    }

    @Test
    fun leftGroupKeepsNoChoresAndNoInvitation() {
        val chore = CreateChoreService(chores, settings, people)(
            PersonId(3), ChoreDraft("dust", "Пыль", ChoreSchedule.continuous()),
        )!!
        chores.replaceResponsibilities(chore.id, listOf(ChoreResponsibility(chore.id, PersonId(3), true)))
        val assign = AssignDueChoresService(chores, events, settings, LowestScoreThenFirstPicker, clock)
        assertEquals(1, assign(GroupId(2)))
        val abandoned = issue.current(PersonId(3))!!.token

        join(PersonId(3), issue.current(PersonId(1))!!.token)

        assertTrue(chores.listByGroup(GroupId(2)).isEmpty())
        assertTrue(events.listOpen(GroupId(2)).isEmpty())
        assertEquals(0, assign(GroupId(2)))
        assertNull(preview(abandoned))
    }

    @Test
    fun profileKeepsReadableNames() {
        val update = UpdatePersonProfileService(people, liveUpdates)
        assertTrue(update(PersonId(1), " Алиса К. ", " ", Gender.FEMALE))
        assertEquals("Алиса К.", people[PersonId(1)]?.dative)
        assertEquals(Gender.FEMALE, people[PersonId(1)]?.gender)

        assertFalse(update(PersonId(1), "  ", "Алисе", Gender.FEMALE))
        assertFalse(update(PersonId(1), "А".repeat(65), "", Gender.FEMALE))
        assertNotNull(people[PersonId(1)])
        assertEquals("Алиса К.", people[PersonId(1)]?.name)
    }

    private fun person(id: Int, name: String, group: Int) =
        Person(PersonId(id), name, GroupId(group), dative = name, username = "user$id")
}

private class InMemoryPeople(vararg people: Person) : PersonRepository {
    private val rows = people.associateBy { it.id }.toMutableMap()

    override fun getPeopleInGroup(groupId: GroupId) = rows.values.filter { it.groupId == groupId }

    override fun get(personId: PersonId) = rows[personId]

    override fun add(person: Person): PersonId {
        rows[person.id] = person
        return person.id
    }

    override fun updateProfile(personId: PersonId, name: String, dative: String, gender: Gender): Boolean {
        val person = rows[personId] ?: return false
        rows[personId] = person.copy(name = name, dative = dative, gender = gender)
        return true
    }

    override fun moveToGroup(personId: PersonId, groupId: GroupId): Boolean {
        val person = rows[personId] ?: return false
        rows[personId] = person.copy(groupId = groupId)
        return true
    }
}

private class InMemoryInvitations : GroupInvitationRepository {
    val rows = mutableMapOf<GroupId, GroupInvitation>()
    private var issued = 0

    override fun findByGroup(groupId: GroupId, now: Instant) = rows[groupId]?.takeIf { it.expiresAt.isAfter(now) }

    override fun findByToken(token: String, now: Instant) =
        rows.values.find { it.token == token && it.expiresAt.isAfter(now) }

    override fun issue(groupId: GroupId, createdBy: PersonId, now: Instant) =
        GroupInvitation("token-${++issued}", groupId, createdBy, now.plusSeconds(600)).also { rows[groupId] = it }

    override fun issueIfAbsent(groupId: GroupId, createdBy: PersonId, now: Instant) =
        findByGroup(groupId, now) ?: issue(groupId, createdBy, now)

    override fun revoke(groupId: GroupId) {
        rows.remove(groupId)
    }
}
