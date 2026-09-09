package tk.vhhg.choredebt.log

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.spi.LoggingEvent
import kotlin.test.Test
import kotlin.test.assertEquals

class OptionalMdcConverterTest {
    @Test
    fun omitsFieldWhenMdcMissing() {
        val converter = personConverter()
        assertEquals("", converter.convert(event(emptyMap())))
    }

    @Test
    fun omitsFieldWhenMdcBlank() {
        val converter = personConverter()
        assertEquals("", converter.convert(event(mapOf("personId" to ""))))
    }

    @Test
    fun writesLabeledValueWhenPresent() {
        val converter = personConverter()
        assertEquals(" person=7", converter.convert(event(mapOf("personId" to "7"))))
    }

    @Test
    fun writesGroupLabelWhenPresent() {
        val converter = OptionalMdcConverter()
        converter.setOptionList(listOf("groupId", "group"))
        converter.start()
        assertEquals(" group=3", converter.convert(event(mapOf("groupId" to "3"))))
        assertEquals("", converter.convert(event(mapOf("personId" to "7"))))
    }

    private fun personConverter(): OptionalMdcConverter {
        val converter = OptionalMdcConverter()
        converter.setOptionList(listOf("personId", "person"))
        converter.start()
        return converter
    }

    private fun event(mdc: Map<String, String>): LoggingEvent {
        val logger = LoggerContext().getLogger("test")
        val event = LoggingEvent("test", logger, Level.INFO, "msg", null, emptyArray())
        event.mdcPropertyMap = mdc
        return event
    }
}
