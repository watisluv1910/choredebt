package tk.vhhg.choredebt.div

import java.time.DateTimeException
import java.time.ZoneOffset

/**
 * Parses optional `X-Timezone` into a [ZoneOffset].
 *
 * Blank, missing, or invalid values become [ZoneOffset.UTC].
 *
 * @param value header value such as `+03:00`
 *
 * @return offset used for history timestamps
 */
internal fun parseTimezoneHeader(value: String?): ZoneOffset {
    if (value.isNullOrBlank()) return ZoneOffset.UTC
    return try {
        ZoneOffset.of(value.trim())
    } catch (_: DateTimeException) {
        ZoneOffset.UTC
    }
}
