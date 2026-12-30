package tk.vhhg.choredebt.tg

import org.telegram.telegrambots.meta.api.methods.send.SendMessage

/** Longest text the Bot API accepts in one message. */
internal const val MAX_MESSAGE_LENGTH = 4096

/**
 * Split a reply longer than `limit` into several messages at line breaks.
 *
 * [MessageFormatter] never lets a markdown entity span lines, so every part
 * remains valid markup. The keyboard stays under the last part.
 *
 * @param limit longest allowed part.
 *
 * @return this message when it fits, otherwise its parts in reading order.
 */
internal fun SendMessage.splitByLength(limit: Int = MAX_MESSAGE_LENGTH): List<SendMessage> {
    if (text.length <= limit) return listOf(this)

    val parts = mutableListOf(StringBuilder())
    for (line in text.lines().flatMap { it.chunked(limit).ifEmpty { listOf("") } }) {
        val current = parts.last()
        when {
            current.isEmpty() -> current.append(line)
            current.length + 1 + line.length <= limit -> current.append('\n').append(line)
            else -> parts += StringBuilder(line)
        }
    }

    return parts.map { it.toString() }.filter { it.isNotBlank() }.let { texts ->
        texts.mapIndexed { index, part ->
            SendMessage(chatId, part).also {
                it.parseMode = parseMode
                if (index == texts.lastIndex) it.replyMarkup = replyMarkup
            }
        }
    }
}
