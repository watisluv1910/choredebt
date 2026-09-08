package tk.vhhg.choredebt.tg

import org.springframework.stereotype.Component
import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import tk.vhhg.choredebt.model.*
import kotlin.math.absoluteValue

/**
 * Builds Russian Telegram replies for debt commands.
 *
 * Amounts are formatted as markdown code spans `` `d,dd` `` using the
 * absolute value in cents. Person names and reasons are markdown-escaped
 * where interpolated. Zero balances and empty histories get short fallback
 * sentences.
 *
 */
@Component
class MessageFormatter {
    companion object {
        /** Multiplier from major currency units to integer cents. */
        const val CENTS_IN_UNIT = 100
    }

    private val String.escapeMarkdown: String  get() {
        val specialChars = listOf(
            "\\", "_", "*", "[", "]", "(", ")", "~", "`",
            ">", "#", "+", "-", "=", "|", "{", "}", ".", "!"
        )

        var escaped = this
        for (char in specialChars) {
            escaped = escaped.replace(char, "\\$char")
        }
        return escaped
    }

    /**
     * Format pairwise balances, omitting zero amounts.
     *
     * @param chatId Telegram chat to reply in.
     * @param balances group balances; entries with amount `0` are skipped.
     *
     * @return `Долгов нет` when nothing remains, otherwise a line per pair.
     */
    fun balance(chatId: Long, balances: List<Balance>): SendMessage {
        val positiveBalances = balances.filter { it.amount != 0L }
        if (positiveBalances.isEmpty()) {
            return SendMessage(chatId.toString(), "Долгов нет")
        }
        val text = buildString {
            appendLine("Долги в этом чате:\n")
            positiveBalances
                .forEach { b ->
                    val p1 = b.person1
                    val p2 = b.person2
                    if (b.amount > 0) {
                        val owes = if (p2.gender == Gender.FEMALE) {
                            "должна"
                        } else {
                            "должен"
                        }
                        appendLine("${p2.name} $owes ${p1.dative} ${format(b.amount)}")
                    } else {
                        val owes = if (p1.gender == Gender.FEMALE) {
                            "должна"
                        } else {
                            "должен"
                        }
                        appendLine("${p1.name} $owes ${p2.dative} ${format(b.amount)}")
                    }
                }
        }

        return SendMessage(chatId.toString(), text.trim())
    }

    /**
     * Confirm cancellation of the last debt transaction.
     *
     * @param chatId Telegram chat to reply in.
     * @param tx cancelled operations, or `null` when the user cannot cancel.
     *
     * @return refusal message, or a listing of removed operations.
     */
    fun cancel(chatId: Long, tx: List<DebtOperation>?): SendMessage {
        if (tx == null) {
            return SendMessage(
                chatId.toString(),
                "Вы не можете отменить последнюю операцию"
            )
        }
        val text = buildString {
            appendLine("Отменена последняя операция:\n")
            tx.forEach { operation: DebtOperation ->
                appendLine(formatOperation(operation))
            }
            appendLine("\nУдалено записей: ${tx.size}")
        }

        return SendMessage(chatId.toString(), text)
    }

    /**
     * Describe a split transaction (amount divided among participants).
     *
     * @param chatId Telegram chat to reply in.
     * @param tx created transaction; empty `body` yields `Нет операций`.
     *
     * @return formatted split summary.
     */
    fun split(chatId: Long, tx: Transaction): SendMessage {
        val ops = tx.body
        if (ops.isEmpty()) {
            return SendMessage(chatId.toString(), "Нет операций")
        }

        val text = buildString {
            appendLine(
                "Разделено ${format(tx.totalAmount)} между ${tx.participants} участниками \\(по ${format(tx.eachAmount)} каждый\\):"
            )

            ops.forEach { op ->
                if (op.hasCorrespondingDebt) {
                    append(formatOperation(op))
                    append(" и теперь ")
                } else {
                    appendLine(formatOperation(op))
                }

            }
        }

        return SendMessage(chatId.toString(), text.trim())
    }

    /**
     * Describe an each-owes transaction (same amount per participant).
     *
     * @param chatId Telegram chat to reply in.
     * @param tx created transaction; empty `body` yields `Нет операций`.
     *
     * @return formatted each-owes summary.
     */
    fun each(chatId: Long, tx: Transaction): SendMessage {
        val ops = tx.body
        if (ops.isEmpty()) {
            return SendMessage(chatId.toString(), "Нет операций")
        }

        val text = buildString {
            appendLine(
                "Разделено ${format(tx.totalAmount)} между ${tx.participants} пользователями \\(по ${format(tx.eachAmount)} каждый\\):"
            )

            ops.forEach { op ->
                if (op.hasCorrespondingDebt) {
                    append(formatOperation(op))
                    append(" и теперь ")
                } else {
                    appendLine(formatOperation(op))
                }

            }
        }

        return SendMessage(chatId.toString(), text.trim())
    }

    /**
     * Render a list of debt operations, each prefixed with `createdAt` plus 6 hours.
     *
     * @param chatId Telegram chat to reply in.
     * @param ops history rows.
     *
     * @return `История пуста` when `ops` is empty.
     */
    fun history(chatId: Long, ops: List<DebtOperation>): SendMessage {
        if (ops.isEmpty()) {
            return SendMessage(chatId.toString(), "История пуста")
        }

        val text = buildString {
            appendLine("История операций:\n")
            ops.forEach {
                append("[${it.createdAt.plusSeconds(3600*6)}] ".escapeMarkdown)
                appendLine(formatOperation(it))
            }
        }

        return SendMessage(chatId.toString(), text.trim())
    }

    private fun formatOperation(op: DebtOperation): String {
        val amount = format(op.amount)
        val p1: Person
        val p2: Person
        if (isPerson1First(op)) {
            p1 = op.person1
            p2 = op.person2
        } else {
            p2 = op.person1
            p1 = op.person2
        }
        val owes = when {
            p2.gender == Gender.FEMALE && op.operationType == OperationType.CHORE -> "внесла в общий фонд"
            p2.gender == Gender.MALE && op.operationType == OperationType.CHORE -> "внёс в общий фонд"
            p2.gender == Gender.MALE && op.operationType == OperationType.DEBT -> "должен"
            p2.gender == Gender.FEMALE && op.operationType == OperationType.DEBT -> "должна"
            p2.gender == Gender.MALE && op.operationType == OperationType.RETURN -> "вернул"
            p2.gender == Gender.FEMALE && op.operationType == OperationType.RETURN -> "вернула"
            op.operationType == OperationType.RETURN -> "вернул"
            else -> "должен"
        }
        val reason = "(${op.reason})".escapeMarkdown
        return if (op.operationType == OperationType.CHORE) {
            "${p2.name} $owes $amount"
        } else {
            "${p2.name} $owes ${p1.dative} $amount"
        } + if (op.reason.isNotBlank()) " $reason" else ""
    }



    private fun format(amount: Long) =
        "`%d,%02d`".format(
            amount.absoluteValue / CENTS_IN_UNIT,
            amount.absoluteValue % CENTS_IN_UNIT
        )

    /**
     * Choose display order: person1 first for positive chore/debt amounts,
     * or for negative return amounts.
     */
    private fun isPerson1First(op: DebtOperation) =
        op.amount > 0L && op.operationType in listOf(
            OperationType.CHORE,
            OperationType.DEBT
        ) || op.amount < 0L && op.operationType == OperationType.RETURN
}
