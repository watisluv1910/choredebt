package tk.vhhg.choredebt.tg

import org.springframework.stereotype.Component
import org.telegram.telegrambots.meta.api.objects.Update
import tk.vhhg.choredebt.model.ChoreRules
import java.math.BigDecimal
import java.math.RoundingMode


/**
 * Turns a Telegram [Update] into a [Command], or `null` if it is not one.
 *
 * Callbacks `check_` and `take_` plus an event id become
 * [CheckChoreCommand] and [TakeChoreCommand]. Slash commands use
 * the first token with a bot suffix `@name` stripped:
 *
 * - `/start` with optional code, `/help`, `/balance`, `/cancel`
 * - `/chores`, `/check` with event id, `/take` with event id
 * - `/active`, `/inactive`
 * - `/trash`, `/dishes` (complete by code)
 * - `/rename` with id and name (both required)
 * - `/history` with optional day count
 * - `/each` with optional users, amount, and optional reason
 *
 * Any other text is a split message: consecutive `#username` tokens,
 * then an amount, then an optional reason. Amounts use comma decimals,
 * `+` sums, and integer cents. Sender `userName` is required;
 * updates without a username are ignored.
 *
 */
@Component
class CommandParser {
    companion object {
        /** Multiplier from major currency units to integer cents. */
        const val CENTS_IN_UNIT = 100
    }

    /**
     * Parse a Telegram update into a [Command].
     *
     * Returns `null` for `null` updates, missing username/chat,
     * unknown slash commands, split text without `#` mentions, or
     * amounts that cannot be parsed.
     *
     * @param update incoming update, or `null`.
     *
     * @return command to handle, or `null` to ignore the update.
     */
    fun parse(update: Update?): Command? {
        val callback = update?.callbackQuery
        if (callback != null) {
            val data = callback.data ?: return null
            val username = callback.from?.userName ?: return null
            val chatId = callback.message?.chatId ?: return null
            val telegramUserId = callback.from?.id
            return when {
                data.startsWith("check_") ->
                    CheckChoreCommand(username, chatId, data.removePrefix("check_").toLongOrNull(), telegramUserId)
                data.startsWith("take_") ->
                    TakeChoreCommand(username, chatId, data.removePrefix("take_").toLongOrNull(), telegramUserId)
                else -> null
            }
        }
        val message = update?.message ?: return null
        val text = message.text?.trim() ?: return null
        val username = message.from?.userName ?: return null
        val chatId = message.chatId
        val telegramUserId = message.from?.id

        if (text.startsWith("/")) {
            return parseSlashCommand(text, username, chatId, telegramUserId)
        }

        return parseSplitCommand(text, username, chatId, telegramUserId)
    }

    private fun parseSlashCommand(
        text: String,
        username: String,
        chatId: Long,
        telegramUserId: Long?,
    ): Command? {
        val tokens = text.split("\\s+".toRegex())
        val cmd = tokens[0].substringBefore("@")

        return when (cmd) {
            "/start" -> StartCommand(username, chatId, tokens.getOrNull(1), telegramUserId)
            "/help" -> HelpCommand(username, chatId, telegramUserId)
            "/balance" -> BalanceCommand(username, chatId, telegramUserId)
            "/cancel" -> CancelCommand(username, chatId, telegramUserId)
            "/chores" -> ListChoresCommand(username, chatId, telegramUserId)
            "/check" -> CheckChoreCommand(username, chatId, tokens.getOrNull(1)?.toLongOrNull(), telegramUserId)
            "/take" -> TakeChoreCommand(username, chatId, tokens.getOrNull(1)?.toLongOrNull(), telegramUserId)
            "/active" -> SetChoreActiveCommand(username, chatId, true, telegramUserId)
            "/inactive" -> SetChoreActiveCommand(username, chatId, false, telegramUserId)
            "/trash" -> CompleteChoreByCodeCommand(username, chatId, ChoreRules.CODE_TRASH, telegramUserId)
            "/dishes" -> CompleteChoreByCodeCommand(username, chatId, ChoreRules.CODE_DISHES, telegramUserId)
            "/rename" -> {
                val eventId = tokens.getOrNull(1)?.toLongOrNull() ?: return null
                val name = tokens.drop(2).joinToString(" ").trim()
                if (name.isEmpty()) return null
                RenameChoreCommand(username, chatId, eventId, name, telegramUserId)
            }

            "/history" -> {
                val days = tokens.getOrNull(1)?.toLongOrNull()
                HistoryCommand(username, chatId, days, telegramUserId)
            }

            "/each" -> parseEachCommand(tokens.drop(1), username, chatId, telegramUserId)

            else -> null
        }
    }

    private fun parseEachCommand(
        tokens: List<String>,
        username: String,
        chatId: Long,
        telegramUserId: Long?,
    ): Command? {
        val (mentions, rest) = extractMentions(tokens)
        val (amount, reason) = extractAmountAndReason(rest) ?: return null

        return EachCommand(
            username = username,
            chatId = chatId,
            obligors = mentions,
            amount = amount,
            reason = reason,
            telegramUserId = telegramUserId,
        )
    }

    private fun parseSplitCommand(
        text: String,
        username: String,
        chatId: Long,
        telegramUserId: Long?,
    ): Command? {
        val tokens = text.split("\\s+".toRegex())

        val (mentions, rest) = extractMentions(tokens)
        val (amount, reason) = extractAmountAndReason(rest) ?: return null

        if (mentions.isEmpty()) return null

        return SplitCommand(
            username = username,
            chatId = chatId,
            obligors = mentions,
            amount = amount,
            reason = reason,
            telegramUserId = telegramUserId,
        )
    }

    private fun extractMentions(
        tokens: List<String>
    ): Pair<List<String>, List<String>> {
        val mentions = mutableListOf<String>()
        val rest = mutableListOf<String>()

        var parsingMentions = true

        for (token in tokens) {
            if (parsingMentions && token.startsWith("#")) {
                mentions.add(token.removePrefix("#"))
            } else {
                parsingMentions = false
                rest.add(token)
            }
        }

        return mentions to rest
    }

    private fun extractAmountAndReason(
        tokens: List<String>
    ): Pair<Long, String>? {
        if (tokens.isEmpty()) return null

        val amountToken = tokens[0]
        val amount = parseAmount(amountToken) ?: return null

        val reason = tokens.drop(1).joinToString(" ")

        return amount to reason
    }

    private fun parseAmount(value: String): Long? {
	return try {
            value.split('+')
		.sumOf { part ->
                    BigDecimal(part.trim().replace(',', '.'))
			.setScale(2, RoundingMode.HALF_UP)
			.multiply(BigDecimal(CENTS_IN_UNIT))
			.longValueExact()
		}
	} catch (_: NumberFormatException) {
            null
	}
    }

}
