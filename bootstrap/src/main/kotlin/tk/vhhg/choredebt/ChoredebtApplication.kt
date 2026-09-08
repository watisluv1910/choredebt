package tk.vhhg.choredebt

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

/**
 * Spring Boot entry point for the choredebt application.
 *
 * Scans `@ConfigurationProperties` types on the classpath and enables
 * scheduling so [tk.vhhg.choredebt.tg.ChoreReminderScheduler] can run
 * even when `bot.token` is unset.
 *
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
class ChoredebtApplication

/**
 * Boot the Spring context.
 *
 * @param args command-line arguments forwarded to Spring Boot.
 */
fun main(args: Array<String>) {
	runApplication<ChoredebtApplication>(*args)
}
