package tk.vhhg.choredebt.model

import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Formats calendar dates in Russian for chore reminders and similar copy.
 *
 * Output looks like `5 января, понедельник`: day of month, genitive month
 * name, then weekday.
 *
 */
object RussianDates {
    private val months = mapOf(
        Month.JANUARY to "января",
        Month.FEBRUARY to "февраля",
        Month.MARCH to "марта",
        Month.APRIL to "апреля",
        Month.MAY to "мая",
        Month.JUNE to "июня",
        Month.JULY to "июля",
        Month.AUGUST to "августа",
        Month.SEPTEMBER to "сентября",
        Month.OCTOBER to "октября",
        Month.NOVEMBER to "ноября",
        Month.DECEMBER to "декабря",
    )
    private val weekdays = mapOf(
        java.time.DayOfWeek.SUNDAY to "воскресенье",
        java.time.DayOfWeek.MONDAY to "понедельник",
        java.time.DayOfWeek.TUESDAY to "вторник",
        java.time.DayOfWeek.WEDNESDAY to "среда",
        java.time.DayOfWeek.THURSDAY to "четверг",
        java.time.DayOfWeek.FRIDAY to "пятница",
        java.time.DayOfWeek.SATURDAY to "суббота",
    )

    /**
     * Format a local date as `d MMMM, weekday` in Russian.
     *
     * @param date calendar date.
     *
     * @return Russian day, genitive month, and weekday.
     */
    fun format(date: LocalDate): String {
        val month = months.getValue(date.month)
        val weekday = weekdays.getValue(date.dayOfWeek)
        return "${date.dayOfMonth} $month, $weekday"
    }

    /**
     * Format the local date of `zoned`.
     *
     * @param zoned date-time whose calendar date is formatted.
     *
     * @return same string as [format].
     */
    fun format(zoned: ZonedDateTime): String = format(zoned.toLocalDate())

    /**
     * Format `instant` as a local date in `zone`.
     *
     * @param instant instant to convert.
     * @param zone    time zone used to obtain the calendar date.
     *
     * @return same string as [format] for that local date.
     */
    fun format(instant: java.time.Instant, zone: ZoneId): String =
        format(instant.atZone(zone).toLocalDate())
}
