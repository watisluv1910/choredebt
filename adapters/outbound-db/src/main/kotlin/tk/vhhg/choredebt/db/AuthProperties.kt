package tk.vhhg.choredebt.db

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * JWT issuer, signing secret, and token lifetimes bound from `auth.*` properties.
 *
 * @param issuer                 value written to the JWT `iss` claim.
 * @param jwtSecret              HMAC-256 signing secret for access and refresh tokens.
 * @param accessTokenExpiration  access-token lifetime in seconds.
 * @param refreshTokenExpiration refresh-token lifetime in seconds.
 */
@ConfigurationProperties(prefix = "auth")
data class AuthProperties(
    val issuer: String,
    val jwtSecret: String,
    val accessTokenExpiration: Long,
    val refreshTokenExpiration: Long
)
