package tk.vhhg.choredebt.db

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "auth")
data class AuthProperties(
    val issuer: String,
    val jwtSecret: String,
    val accessTokenExpiration: Long,
    val refreshTokenExpiration: Long
)
