package tk.vhhg.choredebt.tg

import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component
import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.ChoreReminderBatch
import tk.vhhg.choredebt.port.ReminderDeliveryPort
import io.github.oshai.kotlinlogging.KotlinLogging

/**
 * Sends a [ChoreReminderBatch] through [TelegramBot] when the bot exists.
 *
 * If `bot.token` is unset, [TelegramBot] is not created and
 * [deliver] returns immediately. Blank texts are skipped. Send failures
 * are swallowed. Group chat messages (todo, overdue, inactive) go to
 * [ChoreReminderBatch.groupChatId] when present; personal todos use
 * [ChoreReminderBatch.personalTodos].
 *
 */
@Component
class TelegramReminderDelivery(
    private val bot: ObjectProvider<TelegramBot>,
) : ReminderDeliveryPort {

    private val log = KotlinLogging.logger {}

    /**
     * Deliver one reminder batch, or no-op when the bot bean is unavailable.
     *
     * @param batch texts and chat ids produced by [tk.vhhg.choredebt.service.chore.RunDailyChoreJobService].
     */
    override fun deliver(batch: ChoreReminderBatch) {
        val sender = bot.ifAvailable
        if (sender == null) {
            log.debug(AppMarkers.TELEGRAM) { "reminder skip no bot" }
            return
        }
        fun send(chatId: Long, text: String?) {
            if (text.isNullOrBlank()) return
            runCatching {
                SendMessage(chatId.toString(), text).splitByLength().forEach { sender.execute(it) }
            }
                .onSuccess {
                    log.info(AppMarkers.TELEGRAM) { "reminder delivered chat=$chatId" }
                }
                .onFailure { error ->
                    log.warn(AppMarkers.TELEGRAM, error) {
                        "reminder send failed chat=$chatId"
                    }
                }
        }
        batch.groupChatId?.let { chatId ->
            send(chatId, batch.groupTodo)
            send(chatId, batch.overdueMessage)
            send(chatId, batch.inactiveMessage)
        }
        batch.personalTodos.forEach { (chatId, text) -> send(chatId, text) }
    }
}
