package tk.vhhg.choredebt.service.chore

import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreEvent
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.ChoreUrgency
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OpenChoreItem
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ChoreReminderFormatterTest {
    @Test
    fun finesAreMentionedOnlyWhenTheChoreIsFined() {
        val fined = ChoreReminderFormatter.overdueMessage(
            listOf(overdueItem(penaltyEnabled = true)), ZoneOffset.UTC, penaltiesEnabled = true,
        )
        val notFined = ChoreReminderFormatter.overdueMessage(
            listOf(overdueItem(penaltyEnabled = false)), ZoneOffset.UTC, penaltiesEnabled = true,
        )
        val groupOff = ChoreReminderFormatter.overdueMessage(
            listOf(overdueItem(penaltyEnabled = true)), ZoneOffset.UTC, penaltiesEnabled = false,
        )

        assertContains(fined.orEmpty(), "Начисляются штрафы")
        assertFalse(notFined.orEmpty().contains("штраф"))
        assertFalse(groupOff.orEmpty().contains("штраф"))
    }

    private fun overdueItem(penaltyEnabled: Boolean) = OpenChoreItem(
        event = ChoreEvent(
            id = ChoreEventId(1),
            choreId = ChoreId(1),
            groupId = GroupId(1),
            assignedPersonId = PersonId(1),
            assignedAt = Instant.parse("2026-01-01T00:00:00Z"),
        ),
        chore = Chore(
            id = ChoreId(1),
            groupId = GroupId(1),
            code = "bath",
            name = "Ванная",
            schedule = ChoreSchedule.continuous(),
            penaltyEnabled = penaltyEnabled,
        ),
        assignedPerson = Person(PersonId(1), "Боб", GroupId(1), dative = "Бобу", username = "bob"),
        urgency = ChoreUrgency.OVERDUE,
    )

    @Test
    fun completedAndTakenLines() {
        assertEquals("Мусор выполнено — Алиса", ChoreReminderFormatter.completed("Мусор", "Алиса"))
        assertEquals("Боб назначен на Мусор", ChoreReminderFormatter.taken("Мусор", "Боб"))
    }
}
