package tk.vhhg.choredebt.tg

import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import tk.vhhg.choredebt.service.chore.RunDailyChoreJobService

/**
 * Periodic trigger for the daily chore job (assign, remind, penalties).
 *
 * This component is not gated on `bot.token`. When the bot bean is
 * missing, [TelegramReminderDelivery] no-ops and the job still updates
 * assignments and reminder dates.
 *
 */
@Component
class ChoreReminderScheduler(
    private val runDailyChoreJobService: RunDailyChoreJobService,
) {
    /**
     * Run [RunDailyChoreJobService] every 15 minutes (second 0).
     */
    @Scheduled(cron = "0 */15 * * * *")
    fun tick() {
        runDailyChoreJobService()
    }
}
