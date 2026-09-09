package tk.vhhg.choredebt.service

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tk.vhhg.choredebt.port.NoOpReminderDeliveryPort
import tk.vhhg.choredebt.port.ReminderDeliveryPort

/**
 * Registers a no-op reminder delivery bean when the Telegram adapter is absent (web).
 */
@Configuration
class ReminderDeliveryConfig {
    @Bean
    @ConditionalOnMissingBean(ReminderDeliveryPort::class)
    fun reminderDeliveryPort(): ReminderDeliveryPort = NoOpReminderDeliveryPort
}
