package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.ChoreReminderBatch

/**
 * Outbound port for delivering a group's daily chore reminder.
 *
 * Application services (the daily chore job) call this after building a
 * [ChoreReminderBatch]; adapters send the messages (for example via Telegram).
 *
 */
fun interface ReminderDeliveryPort {
    /**
     * Deliver one group's reminder batch.
     *
     * @param batch group and personal reminder texts to send.
     */
    fun deliver(batch: ChoreReminderBatch)
}

/**
 * No-op [ReminderDeliveryPort] that discards the batch.
 *
 * Used as the constructor default on the daily chore job so callers without a
 * delivery adapter (for example unit tests) still run assignment, penalties,
 * and reminder bookkeeping without sending messages.
 *
 */
object NoOpReminderDeliveryPort : ReminderDeliveryPort {
    override fun deliver(batch: ChoreReminderBatch) = Unit
}
