package tk.vhhg.choredebt.tg

import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component
import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import tk.vhhg.choredebt.model.ChoreReminderBatch
import tk.vhhg.choredebt.port.ReminderDeliveryPort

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
    /**
     * Deliver one reminder batch, or no-op when the bot bean is unavailable.
     *
     * @param batch texts and chat ids produced by [tk.vhhg.choredebt.service.chore.RunDailyChoreJobService].
     */
    override fun deliver(batch: ChoreReminderBatch) {
        val sender = bot.ifAvailable ?: return
        fun send(chatId: Long, text: String?) {
            if (text.isNullOrBlank()) return
            runCatching { sender.execute(SendMessage(chatId.toString(), text)) }
        }
        batch.groupChatId?.let { chatId ->
            send(chatId, batch.groupTodo)
            send(chatId, batch.overdueMessage)
            send(chatId, batch.inactiveMessage)
        }
        batch.personalTodos.forEach { (chatId, text) -> send(chatId, text) }
    }
}
