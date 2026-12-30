package tk.vhhg.choredebt.keycloak

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.jwk.source.JWKSource
import com.nimbusds.jose.jwk.source.JWKSourceBuilder
import com.nimbusds.jose.proc.JWSVerificationKeySelector
import com.nimbusds.jose.proc.SecurityContext
import com.nimbusds.jose.util.DefaultResourceRetriever
import com.nimbusds.jwt.proc.DefaultJWTProcessor
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtClaimValidator
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.oauth2.jwt.JwtIssuerValidator
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.stereotype.Component
import io.github.oshai.kotlinlogging.KotlinLogging
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.Identity
import java.net.URI
import java.time.Duration

/**
 * Verifies Keycloak JWTs with the realm's published keys.
 *
 * Keys are fetched on first use and cached; the last known ones keep working
 * for [KEYS_OUTAGE] when Keycloak does not answer. Access and ID tokens are
 * checked separately, so one can never be used in place of the other, and
 * tokens issued to other clients of the realm are rejected.
 *
 */
@Component
internal class KeycloakTokenVerifier(
    private val properties: KeycloakProperties,
) {

    private val log = KotlinLogging.logger {}

    private val keys: JWKSource<SecurityContext> = JWKSourceBuilder
        .create<SecurityContext>(
            URI(properties.endpoint("certs")).toURL(),
            DefaultResourceRetriever(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS, MAX_KEYS_BYTES),
        )
        .retrying(true)
        .outageTolerant(KEYS_OUTAGE.toMillis())
        .build()

    private val accessTokens = decoder("Bearer")
    private val idTokens = decoder("ID")

    /**
     * Verify an access token.
     *
     * @param token JWT from `Authorization: Bearer` or the session cookie.
     *
     * @return account behind the token, or `null` if it is not valid.
     */
    fun verifyAccessToken(token: String): Identity? = decode(accessTokens, token)?.identity()

    /**
     * Verify the ID token of a browser login.
     *
     * @param token JWT from the token endpoint.
     * @param nonce value sent when the login was started.
     *
     * @return account that signed in, or `null` if the token is not valid for this login.
     */
    fun verifyIdToken(token: String, nonce: String): Identity? = decode(idTokens, token)
        ?.takeIf { properties.clientId in it.audience.orEmpty() && it.getClaimAsString("nonce") == nonce }
        ?.identity()

    private fun decode(decoder: NimbusJwtDecoder, token: String): Jwt? = try {
        decoder.decode(token)
    } catch (error: JwtException) {
        log.debug(AppMarkers.AUTH) { "jwt rejected: ${error.message}" }
        null
    }

    private fun decoder(type: String): NimbusJwtDecoder {
        val processor = DefaultJWTProcessor<SecurityContext>()
        processor.jwsKeySelector = JWSVerificationKeySelector(JWSAlgorithm.Family.SIGNATURE, keys)
        // Claims are checked below, together with the ones Nimbus does not know about.
        processor.setJWTClaimsSetVerifier { _, _ -> }
        return NimbusJwtDecoder(processor).apply {
            setJwtValidator(
                DelegatingOAuth2TokenValidator(
                    JwtTimestampValidator(),
                    JwtIssuerValidator(properties.issuer),
                    JwtClaimValidator<String?>("typ") { it == type },
                    JwtClaimValidator<String?>("azp") { it == properties.clientId },
                )
            )
        }
    }

    private fun Jwt.identity(): Identity? {
        val username = getClaimAsString("preferred_username") ?: return null
        return Identity(
            subject = subject ?: return null,
            username = username,
            name = getClaimAsString("given_name")?.trim()?.ifEmpty { null } ?: username,
        )
    }

    private companion object {
        val KEYS_OUTAGE: Duration = Duration.ofHours(12)
        const val CONNECT_TIMEOUT_MS = 3_000
        const val READ_TIMEOUT_MS = 5_000
        const val MAX_KEYS_BYTES = 256 * 1024
    }
}
