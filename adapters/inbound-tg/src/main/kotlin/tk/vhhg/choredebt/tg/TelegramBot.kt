//package tk.vhhg.choredebt.tg
//
//import org.springframework.stereotype.Component
//import org.telegram.telegrambots.bots.DefaultBotOptions
//import org.telegram.telegrambots.bots.TelegramLongPollingBot
//import org.telegram.telegrambots.meta.api.objects.Update
//import java.util.concurrent.Executor
//
//@Component
//class TelegramBot(
//    private val botConfig: BotConfig,
//    private val commandParser: CommandParser,
//    private val commandHandler: CommandHandler,
//    private val executor: Executor
//) : TelegramLongPollingBot(
//    DefaultBotOptions().apply {
//        botConfig.proxyHost?.let {
//            proxyHost = it
//            proxyType = DefaultBotOptions.ProxyType.HTTP
//        }
//        botConfig.proxyPort?.let { proxyPort = it }
//    },
//    botConfig.token
//) {
//
//    override fun getBotUsername(): String = botConfig.name
//
//    override fun onUpdateReceived(update: Update?) {
//        executor.execute {
//            commandParser.parse(update)
//                ?.let(commandHandler::handleCommand)
//                ?.apply { parseMode = "MarkdownV2" }
//                ?.let(this::execute)
//        }
//    }
//
//}
