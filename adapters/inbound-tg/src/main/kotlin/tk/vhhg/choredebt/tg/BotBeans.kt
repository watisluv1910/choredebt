package tk.vhhg.choredebt.tg

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.telegram.telegrambots.meta.TelegramBotsApi
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import io.github.oshai.kotlinlogging.KotlinLogging
import tk.vhhg.choredebt.log.AppMarkers

/**
 * Telegram long-polling beans, created only when `bot.token` is not blank.
 *
 * Compose always passes `BOT_TOKEN`, empty when the bot is off, so the presence
 * of the property is not enough. [ChoreReminderScheduler] is a separate `@Component` and still
 * runs without a token. [TelegramReminderDelivery] then no-ops because
 * [TelegramBot] is absent.
 *
 */
@Configuration
@ConditionalOnExpression($$"!'${bot.token:}'.isBlank()")
class BotBeans {

    private val log = KotlinLogging.logger {}

    /**
     * Construct [TelegramBot], register it with Telegram in a background
     * thread, and return the bot bean.
     *
     * Registration failures are logged and do not prevent context
     * startup. Update handling runs on `tgExecutor`.
     *
     * @param botConfig token, username, and optional HTTP proxy.
     * @param commandParser turns updates into [Command]s.
     * @param commandHandler executes commands and builds replies.
     * @param executor single-thread executor named `tgExecutor`.
     *
     * @return registered long-polling bot.
     */
    @Bean
    fun provideBot(
        botConfig: BotConfig,
        commandParser: CommandParser,
        commandHandler: CommandHandler,
        @Qualifier("tgExecutor")
        executor: Executor,
    ): TelegramBot {
        val botsApi = TelegramBotsApi(DefaultBotSession::class.java)
        val bot = TelegramBot(
            botConfig,
            commandParser,
            commandHandler,
            executor,
        )
        thread {
            runCatching { botsApi.registerBot(bot) }
                .onFailure { error ->
                    log.error(AppMarkers.TELEGRAM, error) {
                        "telegram bot register failed"
                    }
                }
        }
        return bot
    }

    /**
     * Single-thread executor for parsing and handling Telegram updates.
     *
     * @return executor bean named `tgExecutor`.
     */
    @Bean("tgExecutor")
    fun provideTgExecutor(): Executor = Executors.newSingleThreadExecutor()
}
