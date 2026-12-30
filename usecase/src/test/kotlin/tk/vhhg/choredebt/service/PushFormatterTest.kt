package tk.vhhg.choredebt.service

import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreEvent
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.ChoreUrgency
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OpenChoreItem
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PushFormatterTest {

    private val alice = Person(
        PersonId(1), "Алиса", GroupId(1), gender = Gender.FEMALE, dative = "Алисе", username = "alice",
    )
    private val bob = Person(PersonId(2), "Боб", GroupId(1), Gender.MALE, "Бобу", "bob")

    @Test
    fun debtShowsReasonOperationsAndAuthor() {
        val message = PushFormatter.debt(
            alice,
            listOf(operation(500L, OperationType.RETURN), operation(1_000L, OperationType.DEBT)),
        )
        assertEquals("Продукты", message.title)
        assertEquals("Алиса вернула Бобу 5,00\nБоб должен Алисе 10,00\nДобавила Алиса", message.body)
        assertEquals("/app/debts", message.page)
        assertEquals("Новая операция", PushFormatter.debt(bob, listOf(operation(100L, reason = " "))).title)
    }

    @Test
    fun cancellationReplacesTheOperation() {
        val operations = listOf(operation(1_000L))
        val message = PushFormatter.debtCancelled(bob, operations)
        assertEquals("Боб должен Алисе 10,00\nОтменил Боб", message.body)
        assertEquals(PushFormatter.debt(bob, operations).topic, message.topic)
    }

    @Test
    fun reminderSeparatesOverdueChores() {
        val message = PushFormatter.reminder(
            listOf(
                item("Мусор", ChoreUrgency.NORMAL),
                item("Ванная", ChoreUrgency.OVERDUE),
                item("Кухня", ChoreUrgency.WARNING),
            )
        )
        assertEquals("Просрочено: Ванная\nСделать: Мусор, Кухня", message.body)
        assertEquals("Сделать: Мусор", PushFormatter.reminder(listOf(item("Мусор", ChoreUrgency.NORMAL))).body)
    }

    @Test
    fun choreMessagesOfOneChoreReplaceEachOther() {
        val messages = listOf(
            PushFormatter.choreTurn("Мусор", 7L),
            PushFormatter.choreTaken("Мусор", 7L, alice),
            PushFormatter.choreDone("Мусор", 7L, bob),
        )
        assertEquals(listOf("Мусор", "Дело взяла Алиса", "Дело сделал Боб"), messages.map { it.body })
        assertEquals(setOf("chore-7"), messages.map { it.topic }.toSet())
    }

    @Test
    fun topicsFitTheProtocol() {
        val allowed = Regex("[A-Za-z0-9_-]{1,32}")
        listOf(
            PushFormatter.debt(alice, listOf(operation(100L, transactionId = Long.MAX_VALUE))),
            PushFormatter.choreTurn("Мусор", Long.MAX_VALUE),
            PushFormatter.fine("Мусор", Long.MAX_VALUE, 20_000L),
            PushFormatter.memberJoined(alice),
            PushFormatter.reminder(listOf(item("Мусор", ChoreUrgency.NORMAL))),
            PushFormatter.test(),
        ).forEach { assertTrue(allowed.matches(it.topic), it.topic) }
    }

    private fun operation(
        amount: Long,
        type: OperationType = OperationType.DEBT,
        reason: String = "Продукты",
        transactionId: Long = 3L,
    ) = DebtOperation(
        id = 1L,
        person1 = alice,
        person2 = bob,
        amount = amount,
        createdAt = Instant.EPOCH,
        groupId = GroupId(1),
        operationType = type,
        transactionId = transactionId,
        reason = reason,
    )

    private fun item(name: String, urgency: ChoreUrgency) = OpenChoreItem(
        event = ChoreEvent(ChoreEventId(1), ChoreId(1), GroupId(1), bob.id, Instant.EPOCH),
        chore = Chore(ChoreId(1), GroupId(1), "code", name, ChoreSchedule.continuous()),
        assignedPerson = bob,
        urgency = urgency,
    )
}
