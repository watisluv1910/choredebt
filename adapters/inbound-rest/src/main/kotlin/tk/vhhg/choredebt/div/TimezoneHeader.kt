package tk.vhhg.choredebt.div

import java.time.DateTimeException
import java.time.ZoneOffset

internal fun parseTimezoneHeader(value: String?): ZoneOffset {
    if (value.isNullOrBlank()) return ZoneOffset.UTC
    return try {
        ZoneOffset.of(value.trim())
    } catch (_: DateTimeException) {
        ZoneOffset.UTC
    }
}
