package tk.vhhg.choredebt.service.chore

import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.OpenChoreItem
import tk.vhhg.choredebt.model.RussianDates
import tk.vhhg.choredebt.model.ChoreUrgency
import java.time.ZoneId

/**
 * Format Russian Telegram reminder and status messages for open chores.
 *
 * Overdue copy mentions fines only when `penaltiesEnabled` is `true`.
 * It must not claim that penalties were applied while they are disabled.
 */
object ChoreReminderFormatter {
    /**
     * Format a numbered todo list of open items.
     *
     * @param items open assignments to list.
     * @param zone  timezone used by [RussianDates.format].
     *
     * @return the message body, or `null` when `items` is empty.
     */
    fun todoMessage(items: List<OpenChoreItem>, zone: ZoneId): String? {
        if (items.isEmpty()) return null
        return buildString {
            appendLine("Требуют выполнения:")
            for (item in items) {
                append(item.event.id.value)
                append(". ")
                append(item.chore.name)
                append(": ")
                append(item.assignedPerson.name)
                append(" (")
                append(RussianDates.format(item.event.assignedAt, zone))
                appendLine(")")
            }
        }.trimEnd()
    }

    /**
     * Format overdue copy for punishable chores that are [ChoreUrgency.OVERDUE].
     *
     * When `penaltiesEnabled` is `true` and at least one listed chore is fined,
     * appends a line that fines are being charged.
     *
     * @param items            all open items; non-overdue or non-punishable rows are omitted.
     * @param zone             timezone used by [RussianDates.format].
     * @param penaltiesEnabled whether the group charges automatic fines.
     *
     * @return the message body, or `null` when there are no overdue punishable items.
     */
    fun overdueMessage(items: List<OpenChoreItem>, zone: ZoneId, penaltiesEnabled: Boolean): String? {
        val overdue = items.filter { it.urgency == ChoreUrgency.OVERDUE && it.chore.punishable }
        if (overdue.isEmpty()) return null
        return buildString {
            for (item in overdue) {
                append(item.assignedPerson.name)
                append(if (item.assignedPerson.gender == Gender.FEMALE) " офигела" else " офигел")
                append(" в край❗❗❗ Не сделал")
                if (item.assignedPerson.gender == Gender.FEMALE) append("а")
                append(" ")
                append(item.chore.name)
                append(" (")
                append(RussianDates.format(item.event.assignedAt, zone))
                appendLine(")")
                appendLine()
            }
            if (penaltiesEnabled && overdue.any { it.chore.penaltyEnabled }) {
                appendLine("Начисляются штрафы")
            }
        }.trimEnd()
    }

    /**
     * Format a line per name stating that person is not assigned chores.
     *
     * @param names display names to list.
     *
     * @return joined lines, or `null` when `names` is empty.
     */
    fun inactiveMessage(names: List<String>): String? {
        if (names.isEmpty()) return null
        return names.joinToString("\n") { "$it не назначается на задания" }
    }

    /**
     * Format a one-line completion notice.
     *
     * @param choreName  chore display name.
     * @param personName person who completed it.
     *
     * @return Russian completion sentence.
     */
    fun completed(choreName: String, personName: String): String =
        "$choreName выполнено — $personName"

    /**
     * Format a one-line “taken” notice.
     *
     * @param choreName  chore display name.
     * @param personName person who took the assignment.
     *
     * @return Russian assignment sentence.
     */
    fun taken(choreName: String, personName: String): String =
        "$personName назначен на $choreName"
}
