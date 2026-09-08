package tk.vhhg.choredebt.rest

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration

/**
 * Chore-adapter settings bound from `chore.*`.
 *
 * @param legacyPunishHttp when `true`, [PunishmentController] is registered
 *        (`POST /punish`).
 */
@ConfigurationProperties("chore")
data class ChoreProperties(
    val legacyPunishHttp: Boolean = false,
)

@Configuration
@EnableConfigurationProperties(ChoreProperties::class)
internal class ChorePropertiesConfiguration
