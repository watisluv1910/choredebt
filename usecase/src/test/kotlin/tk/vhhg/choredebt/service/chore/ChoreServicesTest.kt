package tk.vhhg.choredebt.service.chore

import tk.vhhg.choredebt.model.ChoreRules
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.LowestScoreThenFirstPicker
import tk.vhhg.choredebt.port.NoOpReminderDeliveryPort
import tk.vhhg.choredebt.port.ReminderDeliveryPort
import tk.vhhg.choredebt.service.debt.MockDebtRepository
import tk.vhhg.choredebt.service.debt.MockPersonRepository
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChoreServicesTest {
    private val groups = mutableMapOf<PersonId, GroupId>()
    private val people = MockPersonRepository(groups)
    private val chores = MockChoreRepository()
    private val events = MockChoreEventRepository()
    private val settings = MockGroupChoreSettingsRepository()
    private val identity = MockTelegramIdentityRepository()
    private val debts = MockDebtRepository(groups, people)
    private val clock = Clock.fixed(Instant.parse("2026-01-10T12:00:00Z"), ZoneOffset.UTC)

    private val create = CreateChoreService(chores, settings, people)
    private val update = UpdateChoreService(chores, people)
    private val archive = ArchiveChoreService(chores, events, people)
    private val responsibles = GetChoreResponsiblesService(chores, people)
    private val assign = AssignDueChoresService(
        chores, events, settings, LowestScoreThenFirstPicker, clock,
    )
    private val take = TakeChoreEventService(chores, events, people)
    private val complete = CompleteChoreEventsService(
        chores, events, assign, settings, people, clock,
    )
    private val missed = IncrementMissedDaysService(chores, events, settings, clock)
    private val setOwnActive = SetPersonActiveForChoresService(chores, people)
    private val setResponsibilities = SetChoreResponsibilitiesService(chores, people)
    private val punishment = PunishmentService(debts, people)
    private val penalties = EvaluateChorePenaltiesService(
        chores, events, settings, people, punishment, clock,
    )

    @BeforeTest
    fun setUp() {
        groups.clear()
        chores.chores.clear()
        chores.responsibilities.clear()
        events.events.clear()
        settings.clear()
        identity.clear()
        debts.clear()
        people.resetChoreParticipation()
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(2)
    }

    @Test
    fun createAndAssignIntervalChore() {
        val chore = create(
            PersonId(1),
            ChoreDraft("bath", "Ванная", ChoreSchedule.interval(Duration.ofDays(7))),
        )
        assertNotNull(chore)
        chores.replaceResponsibilities(
            chore.id,
            listOf(
                tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(1), true),
                tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(2), true),
            ),
        )
        assertEquals(1, assign(GroupId(1)))
        assertEquals(1, events.listOpen(GroupId(1)).size)
        assertEquals(0, assign(GroupId(1)))
    }

    @Test
    fun groupIsolation() {
        val chore = create(PersonId(1), ChoreDraft("bath", "Ванная", ChoreSchedule.interval(Duration.ofDays(1))))!!
        chores.replaceResponsibilities(
            chore.id,
            listOf(tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(1), true)),
        )
        assign(GroupId(1))
        assertTrue(complete(PersonId(3), events.listOpen(GroupId(1)).map { it.id }).isEmpty())
        assertNull(take(PersonId(3), events.listOpen(GroupId(1)).first().id))
    }

    @Test
    fun takeReassignsWithoutCompleting() {
        val chore = seedOpenChore()
        val event = events.findOpen(chore.id)!!
        val taken = take(PersonId(2), event.id)
        assertNotNull(taken)
        assertEquals(PersonId(2), taken.assignedPersonId)
        assertTrue(taken.isOpen)
    }

    @Test
    fun takeReassignsMultipleSelectedEvents() {
        val first = seedOpenChore()
        val second = seedOpenChore(code = "kitchen", name = "Кухня")
        val selected = listOf(events.findOpen(first.id)!!.id, events.findOpen(second.id)!!.id)

        val taken = take(PersonId(2), selected)

        assertEquals(2, taken.size)
        assertTrue(taken.all { it.assignedPersonId == PersonId(2) && it.isOpen })
    }

    @Test
    fun completeRecordsLateSecondsAndActor() {
        val chore = seedOpenChore()
        val event = events.findOpen(chore.id)!!
        val done = complete(PersonId(2), listOf(event.id)).single()
        assertEquals(PersonId(2), done.completedBy)
        assertEquals(ChoreRules.lateSeconds(event.assignedAt, clock.instant()), done.lateSeconds)
        assertNull(events.findOpen(chore.id))
    }

    @Test
    fun continuousCreatesNextEvent() {
        val chore = create(PersonId(1), ChoreDraft("trash", "Мусор", ChoreSchedule.continuous()))!!
        chores.replaceResponsibilities(
            chore.id,
            listOf(
                tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(1), true),
                tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(2), true),
            ),
        )
        assign(GroupId(1))
        val first = events.findOpen(chore.id)!!
        complete(PersonId(1), listOf(first.id))
        val next = events.findOpen(chore.id)
        assertNotNull(next)
        assertTrue(next.id != first.id)
    }

    @Test
    fun weekdayAlignmentSnapsAssignedAt() {
        val chore = create(
            PersonId(1),
            ChoreDraft(
                "tambur",
                "Прихожая",
                ChoreSchedule.weekdayAligned(Duration.ofDays(7), DayOfWeek.MONDAY),
            ),
        )!!
        chores.replaceResponsibilities(
            chore.id,
            listOf(tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(1), true)),
        )
        settings.save(settings.getOrCreate(GroupId(1)).copy(zoneId = ZoneOffset.UTC))
        assign(GroupId(1))
        val event = events.findOpen(chore.id)!!
        assertEquals(Instant.parse("2026-01-05T00:00:00Z"), event.assignedAt)
    }

    @Test
    fun multipleWeekdaysUseMostRecentSelectedDay() {
        val chore = create(
            PersonId(1),
            ChoreDraft(
                "floors",
                "Полы",
                ChoreSchedule.weekdayAligned(
                    Duration.ofDays(7),
                    setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY),
                ),
            ),
        )!!
        chores.replaceResponsibilities(
            chore.id,
            listOf(tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(1), true)),
        )
        settings.save(settings.getOrCreate(GroupId(1)).copy(zoneId = ZoneOffset.UTC))

        assign(GroupId(1))

        assertEquals(Instant.parse("2026-01-09T00:00:00Z"), events.findOpen(chore.id)?.assignedAt)
    }

    @Test
    fun fairnessPicksLeastDoneActiveMember() {
        val chore = create(PersonId(1), ChoreDraft("dust", "Пыль", ChoreSchedule.interval(Duration.ofDays(1))))!!
        chores.replaceResponsibilities(
            chore.id,
            listOf(
                tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(1), true),
                tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(2), true),
            ),
        )
        events.events += tk.vhhg.choredebt.model.ChoreEvent(
            id = tk.vhhg.choredebt.model.ChoreEventId(99),
            choreId = chore.id,
            groupId = GroupId(1),
            assignedPersonId = PersonId(1),
            assignedAt = Instant.parse("2025-12-01T00:00:00Z"),
            completedAt = Instant.parse("2025-12-01T01:00:00Z"),
            completedBy = PersonId(1),
            lateSeconds = 3600,
        )
        assign(GroupId(1))
        assertEquals(PersonId(2), events.findOpen(chore.id)?.assignedPersonId)
    }

    @Test
    fun inactiveMembersAreSkipped() {
        val chore = create(PersonId(1), ChoreDraft("dust", "Пыль", ChoreSchedule.interval(Duration.ofDays(1))))!!
        chores.replaceResponsibilities(
            chore.id,
            listOf(
                tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(1), false),
                tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(2), true),
            ),
        )
        assign(GroupId(1))
        assertEquals(PersonId(2), events.findOpen(chore.id)?.assignedPersonId)
    }

    @Test
    fun personCanChangeOnlyOwnParticipationState() {
        val chore = create(PersonId(1), ChoreDraft("windows", "Окна", ChoreSchedule.interval(Duration.ofDays(1))))!!
        chores.replaceResponsibilities(
            chore.id,
            listOf(
                tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(1), true),
                tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(2), true),
            ),
        )

        assertTrue(setOwnActive(PersonId(1), false))
        assertFalse(people[PersonId(1)].choresActive)
        assertFalse(chores.listResponsibilities(chore.id).first { it.personId == PersonId(1) }.active)
        assertTrue(chores.listResponsibilities(chore.id).first { it.personId == PersonId(2) }.active)

        assertFalse(setOwnActive(PersonId(1), PersonId(2), false))
        assertTrue(chores.listResponsibilities(chore.id).first { it.personId == PersonId(2) }.active)
    }

    @Test
    fun participationStateCanChangeWithoutAssignedChores() {
        assertTrue(setOwnActive(PersonId(1), false))
        assertFalse(people[PersonId(1)].choresActive)
    }

    @Test
    fun inactivePreferenceAppliesToNewResponsibilities() {
        val chore = create(PersonId(1), ChoreDraft("plants", "Цветы", ChoreSchedule.interval(Duration.ofDays(1))))!!
        assertTrue(setOwnActive(PersonId(1), false))

        assertTrue(
            setResponsibilities(
                PersonId(1),
                chore.id,
                mapOf(PersonId(1) to true, PersonId(2) to true),
            ),
        )
        assertFalse(chores.listResponsibilities(chore.id).first { it.personId == PersonId(1) }.active)
        assertTrue(chores.listResponsibilities(chore.id).first { it.personId == PersonId(2) }.active)
    }

    @Test
    fun returningToChoresResumesOnlyOwnResponsibilities() {
        val own = create(PersonId(1), ChoreDraft("plants", "Цветы", ChoreSchedule.continuous()))!!
        val foreign = create(PersonId(1), ChoreDraft("trash", "Мусор", ChoreSchedule.continuous()))!!
        setResponsibilities(PersonId(1), own.id, mapOf(PersonId(1) to true, PersonId(2) to false))
        setResponsibilities(PersonId(1), foreign.id, mapOf(PersonId(1) to false, PersonId(2) to true))

        assertTrue(setOwnActive(PersonId(1), false))
        assertEquals(setOf(PersonId(1)), responsibles(PersonId(2))[own.id])
        assertTrue(chores.listResponsibilities(own.id).none { it.active })

        assertTrue(setOwnActive(PersonId(1), true))
        assertTrue(chores.listResponsibilities(own.id).first { it.personId == PersonId(1) }.active)
        assertFalse(chores.listResponsibilities(foreign.id).first { it.personId == PersonId(1) }.active)
    }

    @Test
    fun createMakesTheGroupVisibleToTheDailyJob() {
        assertTrue(settings.listGroupIds().isEmpty())
        assertNotNull(create(PersonId(1), ChoreDraft("dust", "Пыль", ChoreSchedule.continuous())))
        assertEquals(listOf(GroupId(1)), settings.listGroupIds())
    }

    @Test
    fun createRejectsCodeOfAnActiveChore() {
        val draft = ChoreDraft("dust", "Пыль", ChoreSchedule.continuous())
        assertNotNull(create(PersonId(1), draft))
        assertNull(create(PersonId(2), draft))
    }

    @Test
    fun createBringsArchivedChoreBackWithEmptyRoster() {
        val chore = seedOpenChore()
        assertTrue(archive(PersonId(1), chore.id))

        val restored = create(PersonId(2), ChoreDraft("bath", "Ванная комната", ChoreSchedule.continuous()))

        assertEquals(chore.id, restored?.id)
        assertEquals("Ванная комната", restored?.name)
        assertEquals(false, restored?.archived)
        assertTrue(chores.listResponsibilities(chore.id).isEmpty())
        assertNull(events.findOpen(chore.id))
    }

    @Test
    fun updateKeepsFieldsMissingFromTheDraft() {
        val chore = create(
            PersonId(1),
            ChoreDraft(
                "bath",
                "Ванная",
                ChoreSchedule.continuous(),
                overdueAfterDays = 3,
                missPrice = 5,
                punishable = false,
                penaltyEnabled = true,
                penaltyAmountCents = 7_700,
            ),
        )!!

        val updated = update(PersonId(1), chore.id, ChoreDraft("bath", "Душ", ChoreSchedule.continuous()))

        assertEquals(chore.copy(name = "Душ"), updated)
    }

    @Test
    fun archivedChoreCollectsNothing() {
        val chore = seedOpenChore(assignedAt = Instant.parse("2025-12-01T00:00:00Z"), penaltyEnabled = true)
        settings.save(settings.getOrCreate(GroupId(1)).copy(penaltyEnabled = true))
        chores.update(chore.copy(archived = true))

        assertEquals(0, missed(GroupId(1)))
        assertEquals(0, penalties(GroupId(1)))
        assertNull(dailyJob()().single().overdueMessage)
    }

    @Test
    fun completedEventCannotBeTaken() {
        val event = events.findOpen(seedOpenChore().id)!!
        complete(PersonId(1), listOf(event.id))
        assertNull(take(PersonId(2), event.id))
        assertEquals(PersonId(1), events.find(event.id)?.completedBy)
    }

    @Test
    fun missedDaysIncrementOncePerDay() {
        val chore = seedOpenChore(assignedAt = Instant.parse("2025-12-01T00:00:00Z"))
        assertEquals(1, missed(GroupId(1)))
        assertEquals(1, chores.listResponsibilities(chore.id).first { it.personId == PersonId(1) }.daysMissed)
        assertEquals(0, missed(GroupId(1)))
    }

    @Test
    fun penaltiesStayDisabledByDefault() {
        seedOpenChore(assignedAt = Instant.parse("2025-12-01T00:00:00Z"))
        assertEquals(0, penalties(GroupId(1)))
        assertTrue(debts.getHistoryAtAndAfter(Instant.EPOCH, GroupId(1)).isEmpty())
    }

    @Test
    fun penaltiesCreateChoreDebtsWhenEnabled() {
        seedOpenChore(assignedAt = Instant.parse("2025-12-01T00:00:00Z"), penaltyEnabled = true)
        settings.save(settings.getOrCreate(GroupId(1)).copy(penaltyEnabled = true))
        assertTrue(penalties(GroupId(1)) > 0)
        assertTrue(
            debts.getHistoryAtAndAfter(Instant.EPOCH, GroupId(1))
                .any { it.operationType == tk.vhhg.choredebt.model.OperationType.CHORE }
        )
    }

    @Test
    fun telegramLinkCodeBindsUser() {
        val issue = IssueTelegramLinkCodeService(identity, clock)
        val link = LinkTelegramIdentityService(identity, clock)
        val code = issue(PersonId(1))
        assertEquals(PersonId(1), link(code, 42L, "alice"))
        assertEquals(PersonId(1), identity.findByTelegramUserId(42L))
    }

    @Test
    fun dailyJobDoesNotClaimFinesWhenDisabled() {
        seedOpenChore(assignedAt = Instant.parse("2025-12-01T00:00:00Z"))
        val job = dailyJob()
        settings.getOrCreate(GroupId(1))
        val batches = job()
        assertEquals(1, batches.size)
        assertTrue(batches[0].overdueMessage?.contains("штраф") != true)
        assertEquals(
            clock.instant().atZone(settings.getOrCreate(GroupId(1)).zoneId).toLocalDate(),
            settings.find(GroupId(1))?.lastReminderLocalDate,
        )
    }

    @Test
    fun dailyJobSkipsWhenSettingsLockMisses() {
        seedOpenChore()
        settings.getOrCreate(GroupId(1))
        settings.skipLock = true
        assertEquals(emptyList(), dailyJob()())
        assertNull(settings.find(GroupId(1))?.lastReminderLocalDate)
    }

    @Test
    fun dailyJobClaimsDayWhenDeliveryFails() {
        seedOpenChore()
        settings.getOrCreate(GroupId(1))
        val job = dailyJob { error("telegram down") }
        assertEquals(emptyList(), job())
        assertEquals(
            clock.instant().atZone(settings.getOrCreate(GroupId(1)).zoneId).toLocalDate(),
            settings.find(GroupId(1))?.lastReminderLocalDate,
        )
    }

    @Test
    fun penaltiesAreClaimedOncePerEventAndDay() {
        seedOpenChore(assignedAt = Instant.parse("2025-12-01T00:00:00Z"), penaltyEnabled = true)
        settings.save(settings.getOrCreate(GroupId(1)).copy(penaltyEnabled = true))
        val claimed = mutableSetOf<Pair<Long, java.time.LocalDate>>()
        val once = EvaluateChorePenaltiesService(
            chores, events, settings, people, punishment, clock,
        ) { eventId, localDate -> claimed.add(eventId.value to localDate) }
        assertTrue(once(GroupId(1)) > 0)
        val before = debts.getHistoryAtAndAfter(Instant.EPOCH, GroupId(1)).size
        assertEquals(0, once(GroupId(1)))
        assertEquals(before, debts.getHistoryAtAndAfter(Instant.EPOCH, GroupId(1)).size)
    }

    private fun dailyJob(
        delivery: ReminderDeliveryPort = NoOpReminderDeliveryPort,
    ) = RunDailyChoreJobService(
        settings,
        ProcessOneGroupDailyJobService(
            settings, chores, events, people, identity, assign, missed, penalties, clock,
        ),
        delivery,
    )

    private fun seedOpenChore(
        assignedAt: Instant = Instant.parse("2026-01-09T12:00:00Z"),
        penaltyEnabled: Boolean = false,
        code: String = "bath",
        name: String = "Ванная",
    ): tk.vhhg.choredebt.model.Chore {
        val chore = create(
            PersonId(1),
            ChoreDraft(
                code,
                name,
                ChoreSchedule.interval(Duration.ofDays(7)),
                penaltyEnabled = penaltyEnabled,
            ),
        )!!
        chores.replaceResponsibilities(
            chore.id,
            listOf(tk.vhhg.choredebt.model.ChoreResponsibility(chore.id, PersonId(1), true)),
        )
        events.insert(
            tk.vhhg.choredebt.model.ChoreEvent(
                id = tk.vhhg.choredebt.model.ChoreEventId(0),
                choreId = chore.id,
                groupId = GroupId(1),
                assignedPersonId = PersonId(1),
                assignedAt = assignedAt,
            )
        )
        return chore
    }
}
