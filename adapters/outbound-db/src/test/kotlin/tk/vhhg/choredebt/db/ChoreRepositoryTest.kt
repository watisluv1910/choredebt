package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreResponsibility
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.ChoreEventRepository
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.testsupport.PostgresDataJpaTest
import java.time.DayOfWeek
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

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

    private fun person(name: String) = Person(
        id = PersonId(0),
        name = name,
        groupId = GroupId(1),
        dative = name,
        username = name,
    )
}
