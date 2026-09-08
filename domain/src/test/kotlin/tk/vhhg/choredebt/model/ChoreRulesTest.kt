package tk.vhhg.choredebt.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChoreRulesTest {

    private val assigned = Instant.parse("2026-01-01T00:00:00Z")

    @Test
    fun urgencyMatchesLegacySevenDayWindow() {
        val now = assigned.plusSeconds(4 * 86_400)
        assertEquals(ChoreUrgency.WARNING, ChoreRules.urgency(assigned, now))
        val overdue = assigned.plusSeconds(7 * 86_400)
        assertEquals(ChoreUrgency.OVERDUE, ChoreRules.urgency(assigned, overdue))
        assertEquals(ChoreUrgency.NORMAL, ChoreRules.urgency(assigned, assigned.plusSeconds(86_400)))
    }

    @Test
    fun neverAssignedIsImmediatelyDue() {
        assertTrue(ChoreRules.isIntervalDue(null, Duration.ofDays(7), Instant.parse("2026-01-01T00:00:00Z")))
    }

    @Test
    fun intervalWaitsForPeriod() {
        val last = Instant.parse("2026-01-01T00:00:00Z")
        val period = Duration.ofDays(7)
        assertFalse(ChoreRules.isIntervalDue(last, period, last.plus(Duration.ofDays(6))))
        assertTrue(ChoreRules.isIntervalDue(last, period, last.plus(Duration.ofDays(7))))
    }

    @Test
    fun fairnessPrefersFewerCompletionsAndMissedDays() {
        val idle = ChoreRules.fairnessScore(doneCount = 0, daysMissed = 0, missPrice = 7)
        val busy = ChoreRules.fairnessScore(doneCount = 3, daysMissed = 0, missPrice = 7)
        val missed = ChoreRules.fairnessScore(doneCount = 3, daysMissed = 7, missPrice = 7)
        assertTrue(idle < busy)
        assertTrue(missed < busy)
        assertEquals(2.0, missed)
    }

    @Test
    fun mondayAlignmentUsesGroupZone() {
        val thursday = Instant.parse("2026-01-08T15:00:00Z") // Thursday
        val aligned = ChoreRules.alignToWeekday(thursday, ZoneOffset.UTC, DayOfWeek.MONDAY)
        assertEquals(Instant.parse("2026-01-05T00:00:00Z"), aligned)
    }

    @Test
    fun multipleWeekdaysAlignToLatestSelectedDay() {
        val saturday = Instant.parse("2026-01-10T12:00:00Z")
        val aligned = ChoreRules.alignToLatestWeekday(
            saturday,
            ZoneOffset.UTC,
            setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY),
        )
        assertEquals(Instant.parse("2026-01-09T00:00:00Z"), aligned)
    }

    @Test
    fun missedIncrementIsOncePerLocalDay() {
        val today = LocalDate.of(2026, 1, 10)
        assertTrue(ChoreRules.shouldIncrementMissed(null, today, overdue = true))
        assertFalse(ChoreRules.shouldIncrementMissed(today, today, overdue = true))
        assertFalse(ChoreRules.shouldIncrementMissed(null, today, overdue = false))
    }

    @Test
    fun lateIsElapsedSecondsNotBoolean() {
        val done = assigned.plusSeconds(3600)
        assertEquals(3600L, ChoreRules.lateSeconds(assigned, done))
    }

    @Test
    fun choreCodesAreStableSlugs() {
        assertTrue(ChoreRules.isValidCode("trash"))
        assertTrue(ChoreRules.isValidCode("dishes"))
        assertFalse(ChoreRules.isValidCode("11"))
        assertFalse(ChoreRules.isValidCode("Trash"))
    }
}
