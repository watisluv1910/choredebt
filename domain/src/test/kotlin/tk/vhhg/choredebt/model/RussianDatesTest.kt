package tk.vhhg.choredebt.model

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class RussianDatesTest {
    @Test
    fun formatsDayMonthWeekday() {
        assertEquals("5 января, понедельник", RussianDates.format(LocalDate.of(2026, 1, 5)))
    }
}
