package tk.vhhg.choredebt.web

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs

/**
 * Parses and formats a fixed GMT offset as `GMT±HH:MM`.
 */
internal object GmtOffset {

    const val MASK = "GMT+00:00"
    private val PATTERN = Regex("""^\s*(?:GMT)?([+-])(\d{1,2})(?::(\d{2}))?\s*$""", RegexOption.IGNORE_CASE)

    /**
     * Format `zone`'s offset at `now` as `GMT±HH:MM`.
     */
    fun format(zone: ZoneId, now: Instant = Instant.now()): String {
        val totalSeconds = zone.rules.getOffset(now).totalSeconds
        val sign = if (totalSeconds >= 0) "+" else "-"
        val absolute = abs(totalSeconds)
        return "GMT$sign%02d:%02d".format(absolute / 3600, (absolute % 3600) / 60)
    }

    /**
     * Parse a typed GMT offset. Incomplete or invalid values yield `null`.
     */
    fun parse(raw: String?): ZoneOffset? {
        val match = PATTERN.matchEntire(raw.orEmpty()) ?: return null
        val hours = match.groupValues[2].toInt()
        val minutes = match.groupValues[3].ifBlank { "00" }.toInt()
        if (hours > 12 || minutes > 59) return null
        val sign = if (match.groupValues[1] == "-") -1 else 1
        return ZoneOffset.ofHoursMinutes(sign * hours, sign * minutes)
    }
}
