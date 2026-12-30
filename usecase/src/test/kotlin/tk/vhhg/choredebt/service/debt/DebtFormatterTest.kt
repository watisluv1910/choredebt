package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class DebtFormatterTest {

    private val alice = Person(
        PersonId(1), "Алиса", GroupId(1), gender = Gender.FEMALE, dative = "Алисе", username = "alice",
    )
    private val sasha = Person(PersonId(2), "Саша", GroupId(1), dative = "Саше", username = "sasha")

    @Test
    fun balanceNamesTheDebtorFirst() {
        assertEquals("Саша должен Алисе 10,00", DebtFormatter.balanceLine(Balance(alice, sasha, 1000L)))
        assertEquals("Алиса должна Саше 10,00", DebtFormatter.balanceLine(Balance(alice, sasha, -1000L)))
        assertEquals("", DebtFormatter.balanceLine(Balance(alice, sasha, 0L)))
    }

    @Test
    fun operationVerbFollowsKindAndGender() {
        assertEquals("Саша должен Алисе 10,00", DebtFormatter.operationLine(operation(1000L)))
        assertEquals("Алиса вернула Саше 5,00", DebtFormatter.operationLine(operation(500L, OperationType.RETURN)))
        assertEquals("Саша внёс в общий фонд 2,00", DebtFormatter.operationLine(operation(200L, OperationType.CHORE)))
    }

    @Test
    fun adaptersDecorateNamesAndAmounts() {
        assertEquals(
            "<Саша> должен <Алисе> 1000c",
            DebtFormatter.operationLine(operation(1000L), text = { "<$it>" }, money = { "${it}c" }),
        )
    }

    private fun operation(amount: Long, type: OperationType = OperationType.DEBT) = DebtOperation(
        id = 1L,
        person1 = alice,
        person2 = sasha,
        amount = amount,
        createdAt = Instant.parse("2026-01-01T00:00:00Z"),
        groupId = GroupId(1),
        operationType = type,
        transactionId = 1L,
        reason = "",
    )
}
