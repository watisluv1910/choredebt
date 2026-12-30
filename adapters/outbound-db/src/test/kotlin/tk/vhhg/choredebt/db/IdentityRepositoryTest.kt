package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Identity
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.GroupInvitationRepository
import tk.vhhg.choredebt.port.IdentityRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.testsupport.PostgresDataJpaTest
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Import(IdentityRepositoryImpl::class, PersonRepositoryImpl::class, GroupInvitationRepositoryImpl::class)
@Suppress("SpringJavaInjectionPointsAutowiringInspection")
class IdentityRepositoryTest(
    @Autowired val identityRepo: IdentityRepository,
    @Autowired val personRepo: PersonRepository,
    @Autowired val invitationRepo: GroupInvitationRepository,
    @Autowired val jdbcTemplate: JdbcTemplate,
) : PostgresDataJpaTest() {

    @Test
    fun firstSignInCreatesPersonInOwnGroup() {
        val alice = identityRepo.createPerson(Identity("sub-a", "alice", "Алиса"))!!
        val bob = identityRepo.createPerson(Identity("sub-b", "bob", "Боб"))!!

        assertEquals("Алиса", alice.name)
        assertEquals("Алиса", alice.dative)
        assertNotEquals(alice.groupId, bob.groupId)
        assertEquals(alice, identityRepo.findPerson("sub-a"))
        assertNull(identityRepo.findPerson("sub-c"))
    }

    @Test
    fun personWithoutAccountIsNotTakenOverByName() {
        personRepo.add(person("Alice"))
        assertNull(identityRepo.createPerson(Identity("sub-a", "alice", "Алиса")))
        assertNull(identityRepo.findPerson("sub-a"))
    }

    @Test
    fun changedUsernameIsFollowedUnlessTaken() {
        val alice = identityRepo.createPerson(Identity("sub-a", "alice", "Алиса"))!!
        identityRepo.createPerson(Identity("sub-b", "bob", "Боб"))

        identityRepo.updateUsername(alice.id, "bob")
        assertEquals("alice", personRepo[alice.id]?.username)
        identityRepo.updateUsername(alice.id, "alice.k")
        assertEquals("alice.k", personRepo[alice.id]?.username)
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun parallelFirstSignInsCreateOnePerson() {
        val subject = UUID.randomUUID().toString()
        val identity = Identity(subject, "race_${subject.replace("-", "")}", "Гонка")
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(4)

        try {
            val signIns = (1..4).map {
                executor.submit<Person?> {
                    start.await()
                    identityRepo.createPerson(identity)
                }
            }
            start.countDown()
            val people = signIns.map { it.get(60, TimeUnit.SECONDS) }

            assertTrue(people.all { it != null })
            assertEquals(1, people.map { it?.id }.toSet().size)
        } finally {
            executor.shutdownNow()
            jdbcTemplate.update("DELETE FROM persons WHERE identity_subject = ?", subject)
        }
    }

    @Test
    fun profileAndGroupCanBeChanged() {
        val id = personRepo.add(person("alice"))
        assertTrue(personRepo.updateProfile(id, "Алиса", "Алисе", Gender.FEMALE))
        assertTrue(personRepo.moveToGroup(id, GroupId(77)))

        val stored = personRepo[id]
        assertEquals("Алисе", stored?.dative)
        assertEquals(Gender.FEMALE, stored?.gender)
        assertEquals(GroupId(77), stored?.groupId)
    }

    @Test
    fun groupHasOneInvitationAtATime() {
        val now = Instant.parse("2026-01-10T12:00:00Z")
        val alice = personRepo.add(person("alice"))
        val first = invitationRepo.issue(GroupId(1), alice, now)
        val second = invitationRepo.issue(GroupId(1), alice, now)

        assertNotEquals(first.token, second.token)
        assertTrue(second.token.length >= 22)
        assertNull(invitationRepo.findByToken(first.token, now))
        assertEquals(second, invitationRepo.findByToken(second.token, now))
        assertEquals(second, invitationRepo.findByGroup(GroupId(1), now))
        assertNull(invitationRepo.findByGroup(GroupId(1), second.expiresAt))

        invitationRepo.revoke(GroupId(1))
        assertNull(invitationRepo.findByToken(second.token, now))
        assertNotNull(invitationRepo.issue(GroupId(1), alice, now))
    }

    private fun person(username: String) = Person(
        id = PersonId(0),
        name = username,
        groupId = GroupId(1),
        dative = username,
        username = username,
    )
}
