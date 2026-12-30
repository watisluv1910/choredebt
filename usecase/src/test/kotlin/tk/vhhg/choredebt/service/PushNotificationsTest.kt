package tk.vhhg.choredebt.service

import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreResponsibility
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushSubscription
import tk.vhhg.choredebt.port.LowestScoreThenFirstPicker
import tk.vhhg.choredebt.port.PushSubscriptionRepository
import tk.vhhg.choredebt.service.chore.AssignDueChoresService
import tk.vhhg.choredebt.service.chore.ChoreDraft
import tk.vhhg.choredebt.service.chore.CompleteChoreEventsService
import tk.vhhg.choredebt.service.chore.CreateChoreService
import tk.vhhg.choredebt.service.chore.EvaluateChorePenaltiesService
import tk.vhhg.choredebt.service.chore.IncrementMissedDaysService
import tk.vhhg.choredebt.service.chore.MockChoreEventRepository
import tk.vhhg.choredebt.service.chore.MockChoreRepository
import tk.vhhg.choredebt.service.chore.MockGroupChoreSettingsRepository
import tk.vhhg.choredebt.service.chore.MockTelegramIdentityRepository
import tk.vhhg.choredebt.service.chore.ProcessOneGroupDailyJobService
import tk.vhhg.choredebt.service.chore.PunishmentService
import tk.vhhg.choredebt.service.chore.RunDailyChoreJobService
import tk.vhhg.choredebt.service.chore.TakeChoreEventService
import tk.vhhg.choredebt.service.debt.CancelDebtTransactionService
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.MockDebtRepository
import tk.vhhg.choredebt.service.debt.MockPersonRepository
import tk.vhhg.choredebt.service.debt.SplitDebtService
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PushNotificationsTest {

    private val ann = PersonId(1)
    private val bob = PersonId(2)
    private val eve = PersonId(3)
    private val group = GroupId(1)
    private val groups = mutableMapOf(ann to group, bob to group, eve to group)
    private val people = MockPersonRepository(groups)
    private val debts = MockDebtRepository(groups, people)
    private val chores = MockChoreRepository()
    private val events = MockChoreEventRepository()
    private val settings = MockGroupChoreSettingsRepository()
    private val clock = Clock.fixed(Instant.parse("2026-01-10T12:00:00Z"), ZoneOffset.UTC)
    private val push = RecordingPushDeliveryPort()
    private val weekly = ChoreSchedule.interval(Duration.ofDays(7))

    private val eachOwe = EachOweService(debts, people, push = push)
    private val cancel = CancelDebtTransactionService(debts, people, push = push)
    private val assign = AssignDueChoresService(
        chores, events, settings, LowestScoreThenFirstPicker, clock, push = push,
    )
    private val take = TakeChoreEventService(chores, events, people, push = push)
    private val complete = CompleteChoreEventsService(chores, events, assign, settings, people, clock, push = push)
    private val penalties = EvaluateChorePenaltiesService(
        chores, events, settings, people, PunishmentService(debts, people), clock, push,
    )

    @Test
    fun everyCounterpartSeesOnlyTheirPart() {
        SplitDebtService(eachOwe)(ann, listOf(ann, bob, eve), 9_000L, "Продукты")

        assertEquals(setOf(bob, eve), push.recipients.toSet())
        assertEquals(2, push.messages.size)
        push.messages.forEach { (_, message) ->
            assertEquals("Продукты", message.title)
            assertEquals(2, message.body.lines().size)
            assertTrue("30,00" in message.body)
        }
    }

    @Test
    fun repaymentWithNewDebtIsOneMessage() {
        eachOwe(bob, listOf(ann), 1_000L, "Кафе")
        push.messages.clear()

        eachOwe(ann, listOf(bob), 1_500L, "Перевод")

        val (recipient, message) = push.messages.single()
        assertEquals(bob, recipient)
        assertEquals(3, message.body.lines().size)
    }

    @Test
    fun cancellationReplacesTheFirstMessage() {
        eachOwe(ann, listOf(bob), 1_000L, "Кафе")
        cancel(ann)

        assertEquals(listOf(bob, bob), push.recipients)
        assertEquals(1, push.messages.map { it.second.topic }.toSet().size)
        assertEquals("Операция отменена", push.messages.last().second.title)
    }

    @Test
    fun rejectedDebtIsSilent() {
        eachOwe(ann, listOf(PersonId(9)), 1_000L, "Кафе")
        eachOwe(ann, listOf(bob), 0L, "Кафе")
        assertTrue(push.messages.isEmpty())
    }

    @Test
    fun choreTakenOrDoneByAnotherIsTold() {
        val first = chore("bath", weekly, listOf(bob))
        val second = chore("floor", weekly, listOf(bob))
        assign(group)
        assertTrue(push.messages.isEmpty(), "the daily job leaves it to the reminder")

        take(ann, openEvent(first))
        complete(ann, listOf(openEvent(first), openEvent(second)))

        assertEquals(listOf(bob, bob), push.recipients)
        assertEquals(listOf("Дело взял", "Дело сделал"), push.messages.map { it.second.body.substringBefore(" Person") })
    }

    @Test
    fun ownChoresAreSilent() {
        val chore = chore("trash", ChoreSchedule.continuous(), listOf(ann))
        assign(group, ann)
        take(ann, openEvent(chore))
        complete(ann, listOf(openEvent(chore)))
        assertTrue(push.messages.isEmpty())
    }

    @Test
    fun continuousChoreCallsTheNextPerson() {
        val chore = chore("trash", ChoreSchedule.continuous(), listOf(bob, eve))
        assign(group, ann)
        assertEquals(listOf(bob), push.recipients)
        push.messages.clear()

        complete(bob, listOf(openEvent(chore)))

        val (recipient, message) = push.messages.single()
        assertEquals(eve, recipient)
        assertEquals("Теперь ваша очередь", message.title)
    }

    @Test
    fun choreThatComesBackIsOneMessage() {
        val chore = chore("trash", ChoreSchedule.continuous(), listOf(bob))
        assign(group)

        complete(ann, listOf(openEvent(chore)))

        val (recipient, message) = push.messages.single()
        assertEquals(bob, recipient)
        assertEquals("Теперь ваша очередь", message.title)
    }

    @Test
    fun dailyJobRemindsAndTellsAboutFinesWithoutTelegram() {
        chore("bath", weekly, listOf(bob), penaltyEnabled = true)
        assign(group)
        events.update(events.listOpen(group).single().copy(assignedAt = Instant.parse("2025-12-01T00:00:00Z")))
        settings.save(settings.getOrCreate(group).copy(penaltyEnabled = true))
        val job = RunDailyChoreJobService(
            settings,
            ProcessOneGroupDailyJobService(
                settings, chores, events, people, MockTelegramIdentityRepository(), assign,
                IncrementMissedDaysService(chores, events, settings, clock), penalties, clock,
            ),
            { error("telegram down") },
            push,
        )

        job()
        job()

        assertEquals(listOf(bob, bob), push.recipients)
        assertEquals(setOf("Штраф за просрочку", "Домашние дела"), push.messages.map { it.second.title }.toSet())
        assertTrue(push.messages.any { it.second.body == "Просрочено: bath" })
    }

    @Test
    fun onlyKnownDevicesAreStoredAndTheNewOneIsConfirmed() {
        val devices = InMemorySubscriptions()
        val subscribe = SubscribePushService(devices, push)
        val phone = PushSubscription(ann, "https://known.example.com/1", "key", "secret")

        assertFalse(subscribe(phone.copy(endpoint = "https://other.example.com/1"), confirm = true))
        assertTrue(subscribe(phone, confirm = true))
        assertTrue(subscribe(phone, confirm = false))
        assertEquals(listOf(phone), devices.rows)
        assertEquals(listOf(ann), push.recipients)

        UnsubscribePushService(devices)(bob, phone.endpoint)
        assertEquals(listOf(phone), devices.rows)
        UnsubscribePushService(devices)(ann, phone.endpoint)
        assertTrue(devices.rows.isEmpty())
    }

    private fun chore(
        code: String,
        schedule: ChoreSchedule,
        responsible: List<PersonId>,
        penaltyEnabled: Boolean = false,
    ): Chore {
        val create = CreateChoreService(chores, settings, people)
        val chore = create(ann, ChoreDraft(code, code, schedule, penaltyEnabled = penaltyEnabled))!!
        chores.replaceResponsibilities(chore.id, responsible.map { ChoreResponsibility(chore.id, it, true) })
        return chore
    }

    private fun openEvent(chore: Chore) = events.findOpen(chore.id)!!.id
}

private class InMemorySubscriptions : PushSubscriptionRepository {
    val rows = mutableListOf<PushSubscription>()

    override fun save(subscription: PushSubscription) {
        remove(subscription.endpoint)
        rows += subscription
    }

    override fun remove(endpoint: String) {
        rows.removeAll { it.endpoint == endpoint }
    }

    override fun list(people: Collection<PersonId>) = rows.filter { it.personId in people }
}
