package tk.vhhg.choredebt

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication

@SpringBootApplication
@ConfigurationPropertiesScan
class ChoredebtApplication

fun main(args: Array<String>) {
	runApplication<ChoredebtApplication>(*args)
}
