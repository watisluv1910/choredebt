package tk.vhhg.choredebt.service

import tk.vhhg.choredebt.model.ChoreUrgency
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.MoneyRules
import tk.vhhg.choredebt.model.OpenChoreItem
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PushMessage
import tk.vhhg.choredebt.service.debt.DebtFormatter

/**
 * Format Russian notifications for people's devices.
 */
object PushFormatter {
    private const val DEBTS = "/app/debts"
    private const val HISTORY = "/app/history"
    private const val CHORES = "/app/chores"
    private const val PROFILE = "/app/profile"

    /**
     * Tell a counterpart about a recorded operation.
     *
     * @param author     person who recorded it.
     * @param operations operations between the author and the recipient; not empty.
     *
     * @return message that opens the balances.
     */
    fun debt(author: Person, operations: List<DebtOperation>): PushMessage = PushMessage(
        title = operations.first().reason.ifBlank { "Новая операция" },
        body = operations.joinToString("\n") { DebtFormatter.operationLine(it) } + "\nДобавил".gendered(author) +
            " ${author.name}",
        page = DEBTS,
        topic = "debt-${operations.first().transactionId}",
    )

    /**
     * Tell a counterpart that an operation was cancelled.
     *
     * @param author     person who cancelled it.
     * @param operations removed operations between the author and the recipient; not empty.
     *
     * @return message that replaces the one about the operation.
     */
    fun debtCancelled(author: Person, operations: List<DebtOperation>): PushMessage = PushMessage(
        title = "Операция отменена",
        body = operations.joinToString("\n") { DebtFormatter.operationLine(it) } + "\nОтменил".gendered(author) +
            " ${author.name}",
        page = HISTORY,
        topic = "debt-${operations.first().transactionId}",
    )

    /**
     * Tell a person that a chore came to them.
     *
     * @param choreName chore display name.
     * @param choreId   chore that gives the message its topic.
     *
     * @return message that opens the board.
     */
    fun choreTurn(choreName: String, choreId: Long): PushMessage =
        PushMessage("Теперь ваша очередь", choreName, CHORES, "chore-$choreId")

    /**
     * Tell a person that somebody took their chore over.
     *
     * @param choreName chore display name.
     * @param choreId   chore that gives the message its topic.
     * @param taker     person who took it.
     *
     * @return message that opens the board.
     */
    fun choreTaken(choreName: String, choreId: Long, taker: Person): PushMessage =
        PushMessage(choreName, "Дело взял".gendered(taker) + " ${taker.name}", CHORES, "chore-$choreId")

    /**
     * Tell a person that somebody finished their chore for them.
     *
     * @param choreName chore display name.
     * @param choreId   chore that gives the message its topic.
     * @param helper    person who finished it.
     *
     * @return message that opens the board.
     */
    fun choreDone(choreName: String, choreId: Long, helper: Person): PushMessage =
        PushMessage(choreName, "Дело сделал".gendered(helper) + " ${helper.name}", CHORES, "chore-$choreId")

    /**
     * Tell a person about an automatic fine.
     *
     * @param choreName   overdue chore.
     * @param choreId     chore that gives the message its topic.
     * @param amountCents fine toward each other member.
     *
     * @return message that opens the balances.
     */
    fun fine(choreName: String, choreId: Long, amountCents: Long): PushMessage = PushMessage(
        title = "Штраф за просрочку",
        body = "$choreName: по ${MoneyRules.format(amountCents)} каждому участнику",
        page = DEBTS,
        topic = "fine-$choreId",
    )

    /**
     * Remind a person about their open chores.
     *
     * @param items open assignments of this person; not empty.
     *
     * @return message that replaces yesterday's reminder.
     */
    fun reminder(items: List<OpenChoreItem>): PushMessage {
        val (overdue, current) = items.partition { it.urgency == ChoreUrgency.OVERDUE }
        val lines = listOf("Просрочено: " to overdue, "Сделать: " to current)
            .filter { (_, chores) -> chores.isNotEmpty() }
            .map { (label, chores) -> label + chores.joinToString(", ") { it.chore.name } }
        return PushMessage("Домашние дела", lines.joinToString("\n"), CHORES, "reminder")
    }

    /**
     * Tell the group about a new member.
     *
     * @param person person who joined.
     *
     * @return message that opens the profile page with the group.
     */
    fun memberJoined(person: Person): PushMessage =
        PushMessage("Нас стало больше", "${person.name} теперь в вашей группе", PROFILE, "member-${person.id.value}")

    /**
     * Confirm that notifications work on this device.
     *
     * @return message that opens the profile page.
     */
    fun test(): PushMessage =
        PushMessage("Уведомления включены", "Так будут приходить новости о долгах и делах", PROFILE, "test")

    private fun String.gendered(person: Person): String = if (person.gender == Gender.FEMALE) this + "а" else this
}
