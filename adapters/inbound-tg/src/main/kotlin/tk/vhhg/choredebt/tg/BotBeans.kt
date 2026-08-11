/*package tk.vhhg.choredebt.tg

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.telegram.telegrambots.meta.TelegramBotsApi
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.concurrent.thread


@Configuration
class BotBeans {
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
            executor
        )
        thread { botsApi.registerBot(bot) }
        return bot
    }

    @Bean("tgExecutor")
    fun provideTgExecutor(): Executor = Executors.newSingleThreadExecutor()
}
*/
