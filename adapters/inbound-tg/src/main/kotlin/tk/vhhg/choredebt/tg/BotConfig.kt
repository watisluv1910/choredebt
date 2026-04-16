package tk.vhhg.choredebt.tg

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("bot")
data class BotConfig(
    val token: String,
    val name: String,
    val proxyHost: String?,
    val proxyPort: Int?
)
