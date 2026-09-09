package tk.vhhg.choredebt.log

import ch.qos.logback.classic.pattern.ClassicConverter
import ch.qos.logback.classic.spi.ILoggingEvent

/**
 * Writes ` label=value` when an MDC key is non-blank; otherwise writes nothing.
 *
 * Pattern option: `%optMdc{mdcKey, label}` e.g. `%optMdc{personId, person}`.
 */
class OptionalMdcConverter : ClassicConverter() {
    override fun convert(event: ILoggingEvent): String {
        val key = firstOption ?: return ""
        val value = event.mdcPropertyMap[key]
        if (value.isNullOrEmpty()) return ""
        val label = optionList?.getOrNull(1) ?: key
        return " $label=$value"
    }
}
