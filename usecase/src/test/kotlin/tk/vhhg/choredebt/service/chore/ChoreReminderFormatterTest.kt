package tk.vhhg.choredebt.service.chore

import kotlin.test.Test
import kotlin.test.assertEquals

class ChoreReminderFormatterTest {
    @Test
    fun completedAndTakenLines() {
        assertEquals("Мусор выполнено — Алиса", ChoreReminderFormatter.completed("Мусор", "Алиса"))
        assertEquals("Боб назначен на Мусор", ChoreReminderFormatter.taken("Мусор", "Боб"))
    }
}
