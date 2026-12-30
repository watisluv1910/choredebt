package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreEvent
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreResponsibility
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.ChoreEventRepository
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.TelegramIdentityRepository
import tk.vhhg.choredebt.testsupport.PostgresDataJpaTest
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Import(
    DebtRepositoryImpl::class,
    GroupPasswordRepositoryImpl::class,
    PersonRepositoryImpl::class,
    ChoreRepositoryImpl::class,
    ChoreEventRepositoryImpl::class,
    GroupChoreSettingsRepositoryImpl::class,
    TelegramIdentityRepositoryImpl::class,
)
@Suppress("SpringJavaInjectionPointsAutowiringInspection")
class ChoreRepositoryTest(
    @Autowired val personRepo: PersonRepository,
    @Autowired val choreRepo: ChoreRepository,
    @Autowired val eventRepo: ChoreEventRepository,
    @Autowired val settingsRepo: tk.vhhg.choredebt.port.GroupChoreSettingsRepository,
    @Autowired val telegramRepo: TelegramIdentityRepository,
) : PostgresDataJpaTest() {
    @Test
    fun createChoreAssignAndComplete() {
        val a = personRepo.add(person("ann"), "")
        val b = personRepo.add(person("bob"), "")
        val chore = choreRepo.create(
            Chore(
                id = ChoreId(0),
                groupId = GroupId(1),
                code = "bath",
                name = "Ванная",
                schedule = ChoreSchedule.interval(Duration.ofDays(7)),
            )
        )
        choreRepo.replaceResponsibilities(
            chore.id,
            listOf(
                ChoreResponsibility(chore.id, a, true),
                ChoreResponsibility(chore.id, b, true),
            ),
        )
        assertEquals(2, choreRepo.listResponsibilities(chore.id).size)
        val settings = settingsRepo.getOrCreate(GroupId(1))
        assertEquals("Europe/Moscow", settings.zoneId.id)
        assertNull(eventRepo.findOpen(chore.id))
    }

    @Test
    fun uniqueCodePerGroup() {
        personRepo.add(person("ann"), "")
        choreRepo.create(
            Chore(ChoreId(0), GroupId(1), "bath", "Ванная", ChoreSchedule.interval(Duration.ofDays(1)))
        )
        assertNotNull(choreRepo.findByCode(GroupId(1), "bath"))
        assertNull(choreRepo.findByCode(GroupId(2), "bath"))
    }

    @Test
    fun multipleWeekdaysRoundTrip() {
        val saved = choreRepo.create(
            Chore(
                ChoreId(0),
                GroupId(1),
                "floors",
                "Полы",
                ChoreSchedule.weekdayAligned(
                    Duration.ofDays(7),
                    setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY),
                ),
            ),
        )

        assertEquals(
            setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY),
            choreRepo.find(saved.id)?.schedule?.alignedWeekdays,
        )
    }

    @Test
    fun resumingParticipationRestoresOnlyPausedRows() {
        val ann = personRepo.add(person("ann"), "")
        val own = choreRepo.create(chore("own"))
        val foreign = choreRepo.create(chore("foreign"))
        choreRepo.replaceResponsibilities(own.id, listOf(ChoreResponsibility(own.id, ann, active = true)))
        choreRepo.replaceResponsibilities(foreign.id, listOf(ChoreResponsibility(foreign.id, ann, active = false)))

        assertEquals(1, choreRepo.setPersonActive(GroupId(1), ann, false))
        val paused = choreRepo.listResponsibilities(own.id).single()
        assertFalse(paused.active)
        assertTrue(paused.responsible)

        assertEquals(1, choreRepo.setPersonActive(GroupId(1), ann, true))
        assertTrue(choreRepo.listResponsibilities(own.id).single().active)
        assertFalse(choreRepo.listResponsibilities(foreign.id).single().responsible)
    }

    @Test
    fun openEventCanBeDroppedAndLatestAssignmentIsFound() {
        val ann = personRepo.add(person("ann"), "")
        val chore = choreRepo.create(chore("bath"))
        assertNull(eventRepo.latestEventAt(chore.id))
        val done = eventRepo.insert(event(chore, ann, "2026-01-01T00:00:00Z"))
        eventRepo.update(done.copy(completedAt = Instant.parse("2026-01-02T00:00:00Z"), completedBy = ann))
        assertNull(eventRepo.findOpen(chore.id))
        val open = eventRepo.insert(event(chore, ann, "2026-01-08T00:00:00Z"))

        assertEquals(open, eventRepo.lock(open.id))
        assertEquals(Instant.parse("2026-01-08T00:00:00Z"), eventRepo.latestEventAt(chore.id))
        eventRepo.deleteOpen(chore.id)

        assertNull(eventRepo.findOpen(chore.id))
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), eventRepo.latestEventAt(chore.id))
        assertEquals(1, eventRepo.completionCount(chore.id, ann))
    }

    @Test
    fun linkingTelegramKeepsParticipationAndMovesTheAccount() {
        val ann = personRepo.add(person("ann"), "")
        val bob = personRepo.add(person("bob"), "")
        personRepo.setChoresActive(ann, false)

        telegramRepo.link(bob, 42L, "@family")
        telegramRepo.link(ann, 42L, "@Family")

        assertEquals(false, personRepo[ann]?.choresActive)
        assertEquals(ann, telegramRepo.findByTelegramUserId(42L))
        assertEquals(ann, telegramRepo.findByTelegramUsername("family"))
        assertNull(telegramRepo.findTelegramUserId(bob))
    }

    private fun chore(code: String) = Chore(
        id = ChoreId(0),
        groupId = GroupId(1),
        code = code,
        name = code,
        schedule = ChoreSchedule.interval(Duration.ofDays(7)),
    )

    private fun event(chore: Chore, personId: PersonId, assignedAt: String) = ChoreEvent(
        id = ChoreEventId(0),
        choreId = chore.id,
        groupId = chore.groupId,
        assignedPersonId = personId,
        assignedAt = Instant.parse(assignedAt),
    )

    private fun person(name: String) = Person(
        id = PersonId(0),
        name = name,
        groupId = GroupId(1),
        dative = name,
        username = name,
    )
}
