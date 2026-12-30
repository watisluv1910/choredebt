package tk.vhhg.choredebt.tg

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Telegram bot settings bound from `bot.*`.
 *
 * [BotBeans] is registered only when `bot.token` is not blank.
 * An HTTP proxy is applied when `proxyHost` is non-null
 * (see [TelegramBot]).
 *
 * @param token Bot API token; empty by default.
 * @param name Telegram bot username returned by [TelegramBot.getBotUsername].
 * @param proxyHost optional HTTP proxy host.
 * @param proxyPort optional HTTP proxy port.
 */
@ConfigurationProperties("bot")
data class BotConfig(
    val token: String = "",
    val name: String = "",
    val proxyHost: String? = null,
    val proxyPort: Int? = null,
)
