package tk.vhhg.choredebt.web

import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryTransaction
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WebAuthAndAmountTest {
    @Test
    fun parsesDecimalAndSum() {
        assertEquals(1234L, DebtsPageController.parseAmount("12,34"))
        assertEquals(300L, DebtsPageController.parseAmount("1+2"))
        assertNull(DebtsPageController.parseAmount("nope"))
    }

    @Test
    fun loginStoresTokensOnSuccess() {
        val repo = object : AuthRepository {
            override fun login(username: String, password: String) =
                AuthResult.Success("a" to "r")
            override fun register(username: String, password: String, groupPassword: String?) = error("x")
            override fun restorePassword(username: String, newPassword: String, groupPassword: String) = error("x")
            override fun refresh(refreshToken: String) = null
            override fun extractUsernameAndPersonId(token: String) = "ann" to PersonId(1)
        }
        val result = repo.login("ann", "pw")
        assertEquals("a", result.tokens.first)
        assertEquals("r", result.tokens.second)
    }
}

class WebFormatsTest {
    private val alice = Person(
        PersonId(1),
        "Алиса",
        GroupId(1),
        gender = Gender.FEMALE,
        dative = "Алисе",
        username = "alice",
    )
    private val bob = Person(
        PersonId(2),
        "Боб",
        GroupId(1),
        gender = Gender.MALE,
        dative = "Бобу",
        username = "bob",
    )

    @Test
    fun balanceLineSaysWhoOwesWhom() {
        assertEquals(
            "Боб должен Алисе 10,00",
            WebFormats.balanceLine(Balance(alice, bob, 1000L)),
        )
        assertEquals(
            "Алиса должна Бобу 10,00",
            WebFormats.balanceLine(Balance(alice, bob, -1000L)),
        )
    }

    @Test
    fun hasNonZeroBalancesIgnoresSettledRows() {
        assertEquals(
            false,
            WebFormats.hasNonZeroBalances(listOf(Balance(alice, bob, 0L))),
        )
        assertEquals(
            true,
            WebFormats.hasNonZeroBalances(listOf(Balance(alice, bob, 0L), Balance(alice, bob, 1L))),
        )
    }

    @Test
    fun personIdIsNumeric() {
        assertEquals(1, WebFormats.personId(alice))
        assertEquals(2, WebFormats.personId(bob))
    }

    @Test
    fun operationLineDistinguishesDebtAndReturn() {
        val debt = DebtOperation(
            id = 1L,
            person1 = alice,
            person2 = bob,
            amount = 1000L,
            createdAt = Instant.parse("2024-01-01T00:00:00Z"),
            groupId = GroupId(1),
            operationType = OperationType.DEBT,
            transactionId = 1L,
            reason = "loan",
        )
        val writeOff = debt.copy(
            id = 2L,
            amount = 500L,
            operationType = OperationType.RETURN,
            reason = "groceries",
        )
        assertEquals("Боб должен Алисе 10,00", WebFormats.operationLine(debt))
        assertEquals("Алиса вернула Бобу 5,00", WebFormats.operationLine(writeOff))
    }

    @Test
    fun addedAtFormatsMoscowLocalTime() {
        assertEquals(
            "01.05.2024 17:30",
            WebFormats.addedAt(Instant.parse("2024-05-01T14:30:00Z")),
        )
        assertEquals(
            "01.05.2024",
            WebFormats.choreAssignedDate(Instant.parse("2024-04-30T22:30:00Z")),
        )
    }
}

class HistoryFilterTest {
    private val alice = Person(
        PersonId(1),
        "Алиса",
        GroupId(1),
        gender = Gender.FEMALE,
        dative = "Алисе",
        username = "alice",
    )
    private val bob = Person(
        PersonId(2),
        "Боб",
        GroupId(1),
        gender = Gender.MALE,
        dative = "Бобу",
        username = "bob",
    )
    private val created = Instant.parse("2024-05-01T14:30:00Z")
    private val debt = DebtOperation(
        id = 1L,
        person1 = alice,
        person2 = bob,
        amount = 1000L,
        createdAt = created,
        groupId = GroupId(1),
        operationType = OperationType.DEBT,
        transactionId = 1L,
        reason = "loan",
    )
    private val tx = HistoryTransaction(1L, "loan", created, listOf(debt))

    private val now = ZonedDateTime.of(2026, 9, 7, 10, 48, 0, 0, HistoryDateTime.ZONE)

    private fun moscow(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0,
        nano: Int = 0,
    ): Instant = LocalDateTime.of(year, month, day, hour, minute, second, nano)
        .atZone(HistoryDateTime.ZONE)
        .toInstant()

    @Test
    fun authorIsLenderOnFirstOperation() {
        assertEquals(alice.id, HistoryFilter.authorOf(tx))
        val returned = tx.copy(
            operations = listOf(debt.copy(amount = -500L, operationType = OperationType.RETURN)),
        )
        assertEquals(bob.id, HistoryFilter.authorOf(returned))
    }

    @Test
    fun matchesAuthorParticipantAndTime() {
        val byAlice = HistoryFilter.parse("1", null, null, null, now = now)
        val byBobAuthor = HistoryFilter.parse("2", null, null, null, now = now)
        val participantBob = HistoryFilter.parse(null, "2", null, null, now = now)
        val participantBobOrUnknown = HistoryFilter.parse(null, "2,3", null, null, now = now)
        val unknownParticipants = HistoryFilter.parse(null, "3,4", null, null, now = now)
        val thatMinute = HistoryFilter.parse(null, null, "01.05.2024 17:30", "01.05.2024 17:30", now = now)
        val later = HistoryFilter.parse(null, null, "01.05.2024 18:00", null, now = now)
        assertEquals(true, byAlice.matches(tx))
        assertEquals(false, byBobAuthor.matches(tx))
        assertEquals(true, participantBob.matches(tx))
        assertEquals(setOf(2, 3), participantBobOrUnknown.participantIds)
        assertEquals(true, participantBobOrUnknown.matches(tx))
        assertEquals(false, unknownParticipants.matches(tx))
        assertEquals(true, thatMinute.matches(tx))
        assertEquals(false, later.matches(tx))
    }

    @Test
    fun fullDateTimeUsesMoscowPattern() {
        val filter = HistoryFilter.parse(null, null, "01.05.2024 17:30", "01.05.2024 17:30", now = now)
        assertEquals(moscow(2024, 5, 1, 17, 30), filter.from)
        assertEquals(moscow(2024, 5, 1, 17, 30, 59, 999_000_000), filter.toInclusive)
        assertEquals(false, filter.dateRangeInvalid)
    }

    @Test
    fun rejectsRangeWhoseStartIsAfterItsEnd() {
        val filter = HistoryFilter.parse(
            null,
            null,
            "02.05.2024 17:30",
            "01.05.2024 17:30",
            now = now,
        )

        assertEquals(true, filter.dateRangeInvalid)
        assertEquals(false, filter.matches(tx))
    }

    @Test
    fun missingTimeIsStartAndEndOfDay() {
        val filter = HistoryFilter.parse(null, null, "01.05.2024", "01.05.2024", now = now)
        assertEquals(moscow(2024, 5, 1, 0, 0), filter.from)
        assertEquals(moscow(2024, 5, 1, 23, 59, 59, 999_000_000), filter.toInclusive)
    }

    @Test
    fun bothDayOnlyUsesCurrentMonth() {
        val filter = HistoryFilter.parse(null, null, "1", "7", now = now)
        assertEquals(moscow(2026, 9, 1, 0, 0), filter.from)
        assertEquals(moscow(2026, 9, 7, 23, 59, 59, 999_000_000), filter.toInclusive)
    }

    @Test
    fun dayOnlyDoesNotBorrowSiblingMonthYear() {
        val filter = HistoryFilter.parse(null, null, "5", "10.03.2024", now = now)
        assertEquals(moscow(2026, 8, 5, 0, 0), filter.from)
        assertEquals(moscow(2024, 3, 10, 23, 59, 59, 999_000_000), filter.toInclusive)
    }

    @Test
    fun monthWithoutYearUsesLastReachedOccurrence() {
        val november = HistoryFilter.parse(null, null, "15.11", null, now = now)
        val march = HistoryFilter.parse(null, null, "15.03", null, now = now)
        assertEquals(moscow(2025, 11, 15, 0, 0), november.from)
        assertEquals(moscow(2026, 3, 15, 0, 0), march.from)
    }

    @Test
    fun rejectsInvalidPattern() {
        val filter = HistoryFilter.parse(null, null, "nope", "2024-05-01T17:30", now = now)
        assertNull(filter.from)
        assertNull(filter.toInclusive)
    }

    @Test
    fun toPageFilterCopiesBounds() {
        val filter = HistoryFilter.parse("1", "2,3", "01.05.2024 17:30", "01.05.2024 17:30", now = now)
        val page = filter.toPageFilter()
        assertEquals(1, page.authorId)
        assertEquals(setOf(2, 3), page.participantIds)
        assertEquals(filter.from, page.from)
        assertEquals(filter.toInclusive, page.toInclusive)
        assertEquals(true, page.active)
    }
}
