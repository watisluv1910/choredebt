package tk.vhhg.choredebt.tg

import org.springframework.stereotype.Component
import org.telegram.telegrambots.meta.api.objects.Update
import java.math.BigDecimal
import java.math.RoundingMode


@Component
class CommandParser {
    companion object {
        const val CENTS_IN_UNIT = 100
    }

    fun parse(update: Update?): Command? {
        val message = update?.message ?: return null
        val text = message.text?.trim() ?: return null
        val username = message.from?.userName ?: return null
        val chatId = message.chatId

        if (text.startsWith("/")) {
            return parseSlashCommand(text, username, chatId)
        }

        return parseSplitCommand(text, username, chatId)
    }

    private fun parseSlashCommand(
        text: String,
        username: String,
        chatId: Long
    ): Command? {
        val tokens = text.split("\\s+".toRegex())

        return when (tokens[0]) {
            "/start" -> StartCommand(username, chatId)
            "/help" -> HelpCommand(username, chatId)
            "/balance" -> BalanceCommand(username, chatId)
            "/cancel" -> CancelCommand(username, chatId)

            "/history" -> {
                val days = tokens.getOrNull(1)?.toLongOrNull()
                HistoryCommand(username, chatId, days)
            }

            "/each" -> parseEachCommand(tokens.drop(1), username, chatId)

            else -> null
        }
    }

    private fun parseEachCommand(
        tokens: List<String>,
        username: String,
        chatId: Long
    ): Command? {
        val (mentions, rest) = extractMentions(tokens)
        val (amount, reason) = extractAmountAndReason(rest) ?: return null

        return EachCommand(
            username = username,
            chatId = chatId,
            obligors = mentions,
            amount = amount,
            reason = reason
        )
    }

    private fun parseSplitCommand(
        text: String,
        username: String,
        chatId: Long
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
            reason = reason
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
