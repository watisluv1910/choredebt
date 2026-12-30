package tk.vhhg.choredebt.web

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Parses history filter date-times in the same pattern as `Время добавления`:
 * `dd.MM.yyyy HH:mm`, with every part after `dd` optional.
 */
internal object HistoryDateTime {

    /** Zone of a group that has no settings yet. */
    val ZONE: ZoneId = ZoneId.of("Europe/Moscow")

    private val PARTS = Regex(
        """^\s*(\d{1,2})(?:\.(\d{1,2})(?:\.(\d{2,4}))?)?(?:\s+(\d{1,2})(?::(\d{1,2}))?)?\s*$""",
    )

    /**
     * Parsed pieces of one field. Missing month/year/time are filled later
     * from `now` without copying from the sibling field.
     */
    data class Parts(
        val day: Int,
        val month: Int?,
        val year: Int?,
        val hour: Int?,
        val minute: Int?,
    ) {
        val dayOnly: Boolean get() = month == null && year == null
    }

    /**
     * Read one field. Returns `null` when blank or not a prefix of
     * `dd.MM.yyyy HH:mm`.
     *
     * @param raw form value.
     *
     * @return parts, or `null`.
     */
    fun parseParts(raw: String?): Parts? {
        if (raw.isNullOrBlank()) return null

        val match = PARTS.matchEntire(raw) ?: return null
        val day = match.groupValues[1].toInt()
        val month = match.groupValues[2].ifBlank { null }?.toInt()
        val yearRaw = match.groupValues[3].ifBlank { null }?.toInt()
        val hour = match.groupValues[4].ifBlank { null }?.toInt()
        val minute = match.groupValues[5].ifBlank { null }?.toInt()

        if (day !in 1..31) return null
        if (month != null && month !in 1..12) return null
        if (hour != null && hour !in 0..23) return null
        if (minute != null && minute !in 0..59) return null

        val year = yearRaw?.let { if (it < 100) 2000 + it else it }

        return Parts(day, month, year, hour, minute)
    }

    /**
     * Resolve `parts` to an instant in the zone of `now`.
     *
     * Missing time is `00:00:00.000` for `from` and
     * `23:59:59.999` for `to`. Missing month/year is filled from
     * `now`: day-only uses the current month when `dayOnlyCurrentMonth`
     * is true (both fields are day-only), otherwise the previous calendar month;
     * `dd.MM` without year uses this year, or last year when that month
     * has not been reached yet.
     *
     * @param parts parsed field.
     * @param toBound `true` for `Дата и время по`.
     * @param now current wall time of the group.
     * @param dayOnlyCurrentMonth both filter fields specified only `dd`.
     *
     * @return instant, or `null` when the calendar date cannot be built.
     */
    fun resolve(
        parts: Parts,
        toBound: Boolean,
        now: ZonedDateTime,
        dayOnlyCurrentMonth: Boolean,
    ): Instant? {
        val yearMonth = yearMonthOf(parts, now, dayOnlyCurrentMonth) ?: return null
        val day = minOf(parts.day, yearMonth.lengthOfMonth())

        val date = try {
            yearMonth.atDay(day)
        } catch (_: DateTimeException) {
            return null
        }

        val local = if (toBound) {
            endOf(date, parts.hour, parts.minute)
        } else {
            startOf(date, parts.hour, parts.minute)
        }

        return local.atZone(now.zone).toInstant()
    }

    private fun yearMonthOf(
        parts: Parts,
        now: ZonedDateTime,
        dayOnlyCurrentMonth: Boolean,
    ): YearMonth? {
        val current = YearMonth.from(now)
        return when {
            parts.year != null && parts.month != null ->
                YearMonth.of(parts.year, parts.month)

            parts.month != null -> {
                val thisYear = YearMonth.of(now.year, parts.month)
                if (parts.month > now.monthValue) thisYear.minusYears(1) else thisYear
            }

            dayOnlyCurrentMonth -> current
            else -> current.minusMonths(1)
        }
    }

    private fun startOf(date: LocalDate, hour: Int?, minute: Int?): LocalDateTime =
        date.atTime(hour ?: 0, minute ?: 0, 0, 0)

    private fun endOf(date: LocalDate, hour: Int?, minute: Int?): LocalDateTime = when {
        hour != null && minute != null -> date.atTime(hour, minute, 59, 999_000_000)
        hour != null -> date.atTime(hour, 59, 59, 999_000_000)
        else -> date.atTime(23, 59, 59, 999_000_000)
    }
}
