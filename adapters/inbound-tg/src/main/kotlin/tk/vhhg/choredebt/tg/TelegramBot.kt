package tk.vhhg.choredebt.tg

import org.telegram.telegrambots.bots.DefaultBotOptions
import org.telegram.telegrambots.bots.TelegramLongPollingBot
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery
import org.telegram.telegrambots.meta.api.objects.Update
import io.github.oshai.kotlinlogging.KotlinLogging
import tk.vhhg.choredebt.log.AppMarkers
import java.util.concurrent.Executor

/**
 * Long-polling Telegram bot that parses updates and sends handler replies.
 *
 * Created by [BotBeans] when `bot.token` is set. Optional HTTP
 * proxy comes from [BotConfig.proxyHost] / [BotConfig.proxyPort].
 * [onUpdateReceived] runs parse and handle on `executor`, then
 * `execute`s a non-null [org.telegram.telegrambots.meta.api.methods.send.SendMessage].
 *
 */
class TelegramBot(
    private val botConfig: BotConfig,
    private val commandParser: CommandParser,
    private val commandHandler: CommandHandler,
    private val executor: Executor,
) : TelegramLongPollingBot(
    DefaultBotOptions().apply {
        botConfig.proxyHost?.let {
            proxyHost = it
            proxyType = DefaultBotOptions.ProxyType.HTTP
        }
        botConfig.proxyPort?.let { proxyPort = it }
    },
    botConfig.token,
) {
    private val log = KotlinLogging.logger {}

    /**
     * Bot username from [BotConfig.name].
     *
     * @return configured username.
     */
    override fun getBotUsername(): String = botConfig.name

    /**
     * Parse the update on `executor` and send the handler's reply, if any.
     *
     * `null` updates, unparsed updates, and commands that produce no
     * message are ignored. `parseMode` is left as the handler set it. Button
     * presses are acknowledged first, otherwise the client keeps showing a
     * spinner. Send failures are logged and do not stop later updates.
     *
     * @param update Telegram update, or `null`.
     */
    override fun onUpdateReceived(update: Update?) {
        executor.execute {
            update?.callbackQuery?.let { callback -> send { execute(AnswerCallbackQuery(callback.id)) } }
            commandParser.parse(update)
                ?.let(commandHandler::handleCommand)
                ?.splitByLength()
                ?.forEach { msg -> send { execute(msg) } }
        }
    }

    private fun send(request: () -> Unit) {
        runCatching(request).onFailure { error ->
            log.warn(AppMarkers.TELEGRAM, error) { "telegram send failed" }
        }
    }
}
