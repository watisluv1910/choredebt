package tk.vhhg.choredebt.web

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GmtOffsetTest {

    private val now = Instant.parse("2026-01-10T12:00:00Z")

    @Test
    fun formatsFixedOffsetAndIanaZone() {
        assertEquals("GMT+00:00", GmtOffset.format(ZoneOffset.UTC, now))
        assertEquals("GMT+03:00", GmtOffset.format(ZoneOffset.ofHours(3), now))
        assertEquals("GMT-05:30", GmtOffset.format(ZoneOffset.ofHoursMinutes(-5, -30), now))
        assertEquals("GMT+03:00", GmtOffset.format(ZoneId.of("Europe/Moscow"), now))
    }

    @Test
    fun parsesTypedGmtOffset() {
        assertEquals(ZoneOffset.ofHours(3), GmtOffset.parse("GMT+03:00"))
        assertEquals(ZoneOffset.ofHours(-5), GmtOffset.parse("gmt-05:00"))
        assertEquals(ZoneOffset.ofHoursMinutes(-5, -30), GmtOffset.parse("GMT-05:30"))
        assertEquals(ZoneOffset.ofHours(3), GmtOffset.parse("+03:00"))
        assertEquals(ZoneOffset.ofHours(-12), GmtOffset.parse("GMT-12:00"))
        assertEquals(ZoneOffset.ofHours(12), GmtOffset.parse("GMT+12:00"))
        assertNull(GmtOffset.parse("GMT+"))
        assertNull(GmtOffset.parse("Europe/Moscow"))
        assertNull(GmtOffset.parse("GMT+13:00"))
        assertNull(GmtOffset.parse("GMT+99:00"))
    }
}
