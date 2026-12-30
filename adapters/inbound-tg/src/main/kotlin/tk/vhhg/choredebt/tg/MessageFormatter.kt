package tk.vhhg.choredebt.tg

import org.springframework.stereotype.Component
import org.telegram.telegrambots.meta.api.methods.ParseMode
import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.MoneyRules
import tk.vhhg.choredebt.model.Transaction
import tk.vhhg.choredebt.service.debt.DebtFormatter
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Builds Russian Telegram replies for debt commands.
 *
 * Amounts are formatted as markdown code spans `` `d,dd` `` using the
 * absolute value in cents. Replies that contain markup are sent with
 * [ParseMode.MARKDOWNV2], so person names and reasons are always escaped.
 * Zero balances and empty histories get short plain-text sentences.
 *
 */
@Component
class MessageFormatter {
    private val historyTimestamp: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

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
            positiveBalances.forEach { balance ->
                appendLine(DebtFormatter.balanceLine(balance, { it.escapeMarkdown }, ::format))
            }
        }

        return markdown(chatId, text.trim())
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

        return markdown(chatId, text)
    }

    /**
     * Describe a split transaction (amount divided among participants).
     *
     * @param chatId Telegram chat to reply in.
     * @param tx created transaction; empty `body` yields `Нет операций`.
     *
     * @return formatted split summary.
     */
    fun split(chatId: Long, tx: Transaction): SendMessage = summary(chatId, tx, "участниками")

    /**
     * Describe an each-owes transaction (same amount per participant).
     *
     * @param chatId Telegram chat to reply in.
     * @param tx created transaction; empty `body` yields `Нет операций`.
     *
     * @return formatted each-owes summary.
     */
    fun each(chatId: Long, tx: Transaction): SendMessage = summary(chatId, tx, "пользователями")

    /**
     * Render a list of debt operations, each prefixed with its local time.
     *
     * @param chatId Telegram chat to reply in.
     * @param ops history rows.
     * @param zone group time zone used for the timestamps.
     *
     * @return `История пуста` when `ops` is empty.
     */
    fun history(chatId: Long, ops: List<DebtOperation>, zone: ZoneId): SendMessage {
        if (ops.isEmpty()) {
            return SendMessage(chatId.toString(), "История пуста")
        }

        val text = buildString {
            appendLine("История операций:\n")
            ops.forEach {
                append("[${historyTimestamp.format(it.createdAt.atZone(zone))}] ".escapeMarkdown)
                appendLine(formatOperation(it))
            }
        }

        return markdown(chatId, text.trim())
    }

    private fun summary(chatId: Long, tx: Transaction, participants: String): SendMessage {
        val ops = tx.body
        if (ops.isEmpty()) {
            return SendMessage(chatId.toString(), "Нет операций")
        }

        val text = buildString {
            appendLine(
                "Разделено ${format(tx.totalAmount)} между ${tx.participants} $participants \\(по ${format(tx.eachAmount)} каждый\\):"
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

        return markdown(chatId, text.trim())
    }

    private fun markdown(chatId: Long, text: String): SendMessage =
        SendMessage(chatId.toString(), text).apply { parseMode = ParseMode.MARKDOWNV2 }

    private fun formatOperation(op: DebtOperation): String {
        val reason = "(${op.reason})".escapeMarkdown
        return DebtFormatter.operationLine(op, { it.escapeMarkdown }, ::format) +
            if (op.reason.isNotBlank()) " $reason" else ""
    }

    private fun format(amount: Long) = "`${MoneyRules.format(amount)}`"
}
