package tk.vhhg.choredebt.div

import tk.vhhg.choredebt.div.page.HistoryListEntry
import tk.vhhg.choredebt.div.page.asDivText
import tk.vhhg.choredebt.div.page.formatCachedHistoryTimestamp
import tk.vhhg.choredebt.div.page.formatGmtOffsetLabel
import tk.vhhg.choredebt.div.page.formatHistoryDateMarker
import tk.vhhg.choredebt.div.page.formatHistoryTimestamp
import tk.vhhg.choredebt.div.page.formatOperation
import tk.vhhg.choredebt.div.page.interleaveHistoryDateMarkers
import tk.vhhg.choredebt.div.page.localDate
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryTransaction
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class HistoryFormattingTest {

    private val alice = Person(
        PersonId(1),
        "Алиса",
        GroupId(1),
        gender = Gender.FEMALE,
        dative = "алисе",
        username = "alice",
    )
    private val bob = Person(
        PersonId(2),
        "Боб",
        GroupId(1),
        gender = Gender.MALE,
        dative = "бобу",
        username = "bob",
    )

    private fun op(
        amount: Long,
        type: OperationType = OperationType.DEBT,
        id: Long = 1L,
        createdAt: Instant = Instant.parse("2024-05-01T14:30:00Z"),
        transactionId: Long = 7L,
        reason: String = "пицца",
        person1: Person = alice,
        person2: Person = bob,
    ) = DebtOperation(
        id = id,
        person1 = person1,
        person2 = person2,
        amount = amount,
        createdAt = createdAt,
        groupId = GroupId(1),
        operationType = type,
        transactionId = transactionId,
        reason = reason,
    )

    private fun tx(
        transactionId: Long,
        createdAt: Instant,
        reason: String = "r-$transactionId",
    ) = HistoryTransaction(
        transactionId = transactionId,
        reason = reason,
        createdAt = createdAt,
        operations = listOf(
            op(
                amount = 10L,
                transactionId = transactionId,
                createdAt = createdAt,
                reason = reason,
            ),
        ),
    )

    @Test
    fun typedTextIsNeverAnExpression() {
        assertEquals("""скидка 5\10 @home""", """скидка 5\10 @home""".asDivText())
        assertEquals("""\@{money} \\@ \\\@{""", """@{money} \@ \@{""".asDivText())
    }

    @Test
    fun timestampIsDdMmYyyyHhMmInZone() {
        assertEquals(
            "01.05.2024 14:30",
            formatHistoryTimestamp(Instant.parse("2024-05-01T14:30:00Z")),
        )
        assertEquals(
            "01.05.2024 17:30",
            formatHistoryTimestamp(Instant.parse("2024-05-01T14:30:00Z"), ZoneOffset.ofHours(3)),
        )
        assertEquals(
            "05.05.2024 14:30",
            formatHistoryTimestamp(Instant.parse("2024-05-05T14:30:00Z")),
        )
    }

    @Test
    fun cachedTimestampAppendsGmtOffset() {
        assertEquals(
            "01.05.2024 17:30 GMT+3",
            formatCachedHistoryTimestamp(
                Instant.parse("2024-05-01T14:30:00Z"),
                ZoneOffset.ofHours(3),
            ),
        )
        assertEquals(
            "01.05.2024 14:30 GMT+0",
            formatCachedHistoryTimestamp(Instant.parse("2024-05-01T14:30:00Z")),
        )
        assertEquals(
            "01.05.2024 09:00 GMT-5:30",
            formatCachedHistoryTimestamp(
                Instant.parse("2024-05-01T14:30:00Z"),
                ZoneOffset.ofHoursMinutes(-5, -30),
            ),
        )
    }

    @Test
    fun gmtOffsetLabelOmitsZeroMinutes() {
        assertEquals("GMT+0", formatGmtOffsetLabel(ZoneOffset.UTC))
        assertEquals("GMT+3", formatGmtOffsetLabel(ZoneOffset.ofHours(3)))
        assertEquals("GMT-5:30", formatGmtOffsetLabel(ZoneOffset.ofHoursMinutes(-5, -30)))
    }

    @Test
    fun localDateUsesZone() {
        val instant = Instant.parse("2024-05-01T22:00:00Z")
        assertEquals(LocalDate.of(2024, 5, 1), localDate(instant, ZoneOffset.UTC))
        assertEquals(LocalDate.of(2024, 5, 2), localDate(instant, ZoneOffset.ofHours(3)))
    }

    @Test
    fun parseTimezoneHeaderFallsBackToUtc() {
        assertEquals(ZoneOffset.UTC, parseTimezoneHeader(null))
        assertEquals(ZoneOffset.UTC, parseTimezoneHeader(""))
        assertEquals(ZoneOffset.UTC, parseTimezoneHeader("not-a-zone"))
        assertEquals(ZoneOffset.ofHours(3), parseTimezoneHeader("+03:00"))
        assertEquals(ZoneOffset.of("Z"), parseTimezoneHeader("Z"))
    }

    @Test
    fun dateMarkerIsRussianDayMonthYear() {
        assertEquals("1 мая 2024", formatHistoryDateMarker(LocalDate.of(2024, 5, 1)))
    }

    @Test
    fun debtUsesGenderedVerbAndDative() {
        assertEquals(
            "Боб должен алисе 1,00",
            formatOperation(op(amount = 100L, type = OperationType.DEBT)),
        )
        assertEquals(
            "Алиса должна бобу 1,00",
            formatOperation(op(amount = -100L, type = OperationType.DEBT)),
        )
    }

    @Test
    fun returnUsesGenderedVerbAndSwappedPartiesForPositiveAmount() {
        assertEquals(
            "Алиса вернула бобу 0,50",
            formatOperation(op(amount = 50L, type = OperationType.RETURN)),
        )
    }

    @Test
    fun choreOmitsCounterparty() {
        assertEquals(
            "Боб внёс в общий фонд 0,10",
            formatOperation(op(amount = 10L, type = OperationType.CHORE)),
        )
        assertEquals(
            "Алиса внесла в общий фонд 0,10",
            formatOperation(op(amount = -10L, type = OperationType.CHORE)),
        )
    }

    @Test
    fun interleaveInsertsMarkerOnDayChange() {
        val day1 = Instant.parse("2024-05-02T10:00:00Z")
        val day2 = Instant.parse("2024-05-01T10:00:00Z")
        val entries = interleaveHistoryDateMarkers(
            listOf(tx(3, day1), tx(2, day1), tx(1, day2)),
            previousDay = null,
        )
        assertEquals(
            listOf(
                HistoryListEntry.DateMarker(LocalDate.of(2024, 5, 2)),
                HistoryListEntry.Transaction(tx(3, day1)),
                HistoryListEntry.Transaction(tx(2, day1)),
                HistoryListEntry.DateMarker(LocalDate.of(2024, 5, 1)),
                HistoryListEntry.Transaction(tx(1, day2)),
            ),
            entries,
        )
    }

    @Test
    fun interleaveUsesZoneForDayBoundaries() {
        // 22:00 UTC on May 1 is already May 2 in UTC+3
        val lateUtc = Instant.parse("2024-05-01T22:00:00Z")
        val earlyUtc = Instant.parse("2024-05-01T10:00:00Z")
        val zone = ZoneOffset.ofHours(3)
        val entries = interleaveHistoryDateMarkers(
            listOf(tx(2, lateUtc), tx(1, earlyUtc)),
            previousDay = null,
            zone = zone,
        )
        assertEquals(
            listOf(
                HistoryListEntry.DateMarker(LocalDate.of(2024, 5, 2)),
                HistoryListEntry.Transaction(tx(2, lateUtc)),
                HistoryListEntry.DateMarker(LocalDate.of(2024, 5, 1)),
                HistoryListEntry.Transaction(tx(1, earlyUtc)),
            ),
            entries,
        )
    }

    @Test
    fun interleaveSuppressesDuplicateMarkerWhenPreviousDayMatches() {
        val day = Instant.parse("2024-05-01T18:00:00Z")
        val entries = interleaveHistoryDateMarkers(
            listOf(tx(2, day), tx(1, day)),
            previousDay = LocalDate.of(2024, 5, 1),
        )
        assertEquals(
            listOf(
                HistoryListEntry.Transaction(tx(2, day)),
                HistoryListEntry.Transaction(tx(1, day)),
            ),
            entries,
        )
    }

    @Test
    fun reverseInterleavePutsMarkerAfterEachDayGroup() {
        val day1 = Instant.parse("2024-05-02T10:00:00Z")
        val day2 = Instant.parse("2024-05-01T10:00:00Z")
        val entries = interleaveHistoryDateMarkers(
            listOf(tx(3, day1), tx(2, day1), tx(1, day2)),
            previousDay = null,
            reverse = true,
            hasMore = false,
        )
        assertEquals(
            listOf(
                HistoryListEntry.Transaction(tx(3, day1)),
                HistoryListEntry.Transaction(tx(2, day1)),
                HistoryListEntry.DateMarker(LocalDate.of(2024, 5, 2)),
                HistoryListEntry.Transaction(tx(1, day2)),
                HistoryListEntry.DateMarker(LocalDate.of(2024, 5, 1)),
            ),
            entries,
        )
    }

    @Test
    fun reverseInterleaveDefersTrailingMarkerWhenHasMore() {
        val day = Instant.parse("2024-05-01T18:00:00Z")
        val entries = interleaveHistoryDateMarkers(
            listOf(tx(2, day), tx(1, day)),
            previousDay = null,
            reverse = true,
            hasMore = true,
        )
        assertEquals(
            listOf(
                HistoryListEntry.Transaction(tx(2, day)),
                HistoryListEntry.Transaction(tx(1, day)),
            ),
            entries,
        )
    }

    @Test
    fun reverseInterleaveClosesPreviousDayWhenNextPageStartsNewDay() {
        val may1 = Instant.parse("2024-05-01T18:00:00Z")
        val apr30 = Instant.parse("2024-04-30T18:00:00Z")
        val entries = interleaveHistoryDateMarkers(
            listOf(tx(1, apr30)),
            previousDay = LocalDate.of(2024, 5, 1),
            reverse = true,
            hasMore = false,
        )
        assertEquals(
            listOf(
                HistoryListEntry.DateMarker(LocalDate.of(2024, 5, 1)),
                HistoryListEntry.Transaction(tx(1, apr30)),
                HistoryListEntry.DateMarker(LocalDate.of(2024, 4, 30)),
            ),
            entries,
        )
        // previousDay same as first day → no premature close
        assertEquals(
            listOf(
                HistoryListEntry.Transaction(tx(2, may1)),
                HistoryListEntry.Transaction(tx(1, may1)),
                HistoryListEntry.DateMarker(LocalDate.of(2024, 5, 1)),
            ),
            interleaveHistoryDateMarkers(
                listOf(tx(2, may1), tx(1, may1)),
                previousDay = LocalDate.of(2024, 5, 1),
                reverse = true,
                hasMore = false,
            ),
        )
    }
}
