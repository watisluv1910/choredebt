package tk.vhhg.choredebt.model

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class DebtRulesTest {

    private val alice = Person(PersonId(1), "Алиса", GroupId(1), dative = "Алисе", username = "alice")
    private val bob = Person(PersonId(2), "Боб", GroupId(1), dative = "Бобу", username = "bob")

    @Test
    fun shareCoversTheWholeAmount() {
        assertEquals(3334L, DebtRules.share(10_000L, 3))
        assertEquals(5000L, DebtRules.share(10_000L, 2))
        assertEquals(0L, DebtRules.share(0L, 3))
    }

    @Test
    fun negativeShareMirrorsThePositiveOne() {
        assertEquals(-3334L, DebtRules.share(-10_000L, 3))
        assertEquals(-5000L, DebtRules.share(-10_000L, 2))
    }

    @Test
    fun shareNeedsParticipants() {
        assertFailsWith<IllegalArgumentException> { DebtRules.share(100L, 0) }
    }

    @Test
    fun storedAuthorWinsOverTheLender() {
        assertEquals(alice.id, operation(-500L, createdBy = alice.id).author)
        assertEquals(bob.id, operation(-500L).author)
        assertEquals(alice.id, operation(500L).author)
    }

    @Test
    fun automaticFineHasNoAuthor() {
        assertNull(operation(500L, OperationType.CHORE).author)
    }

    private fun operation(
        amount: Long,
        type: OperationType = OperationType.DEBT,
        createdBy: PersonId? = null,
    ) = DebtOperation(
        id = 1L,
        person1 = alice,
        person2 = bob,
        amount = amount,
        createdAt = Instant.parse("2026-01-01T00:00:00Z"),
        groupId = GroupId(1),
        operationType = type,
        transactionId = 1L,
        reason = "",
        createdBy = createdBy,
    )
}
