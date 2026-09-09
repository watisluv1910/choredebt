package tk.vhhg.choredebt

import org.springframework.boot.WebApplicationType
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

/**
 * Spring Boot entry point for the Telegram worker.
 *
 * Scheduling runs [tk.vhhg.choredebt.tg.ChoreReminderScheduler]. There is no
 * public HTTP server and no SSE hubs.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
class ChoredebtWorkerApplication

/**
 * Boot the worker context without a servlet container.
 *
 * @param args command-line arguments forwarded to Spring Boot.
 */
fun main(args: Array<String>) {
    runApplication<ChoredebtWorkerApplication>(*args) {
        setWebApplicationType(WebApplicationType.NONE)
    }
}
