package tk.vhhg.choredebt

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

/**
 * Spring Boot entry point for the HTTP / SSE / DivKit application.
 *
 * Scheduling is enabled for the DivKit SSE heartbeat. The daily chore job
 * and Telegram long-poller are not on this classpath.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
class ChoredebtWebApplication

/**
 * Boot the web context.
 *
 * @param args command-line arguments forwarded to Spring Boot.
 */
fun main(args: Array<String>) {
    runApplication<ChoredebtWebApplication>(*args)
}
