package tk.vhhg.choredebt.keycloak

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Repository
import org.springframework.web.client.RestClientException
import org.springframework.web.util.UriComponentsBuilder
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.BrowserLogin
import tk.vhhg.choredebt.model.Identity
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.UsernameRules
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.port.BrowserLoginPort
import tk.vhhg.choredebt.port.IdentityRepository
import tk.vhhg.choredebt.service.SignInService
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Keycloak implementation of [AuthRepository] and [BrowserLoginPort].
 *
 * Browsers use the authorization code flow with PKCE. Clients that draw their
 * own login form (DivKit, JSON API) use the direct access grant of the same
 * client. Either way the app stores no passwords and no tokens: people are
 * matched by the account's `sub` through [SignInService].
 *
 */
@Repository
internal class KeycloakAuthRepository(
    private val client: KeycloakClient,
    private val tokenVerifier: KeycloakTokenVerifier,
    private val properties: KeycloakProperties,
    private val identityRepository: IdentityRepository,
    private val signInService: SignInService,
) : AuthRepository, BrowserLoginPort {

    private val log = KotlinLogging.logger {}

    private val random = SecureRandom()

    /**
     * Build the authorization URL with fresh `state`, `nonce`, and PKCE verifier.
     *
     * @param redirectUri  registered callback address.
     * @param registration adds `prompt=create`, which opens the registration form.
     *
     * @return URL on [KeycloakProperties.publicUrl] and the generated secrets.
     */
    override fun begin(redirectUri: String, registration: Boolean): BrowserLogin {
        val state = secret()
        val nonce = secret()
        val codeVerifier = secret()
        val parameters = buildMap {
            put("response_type", "code")
            put("client_id", properties.clientId)
            put("scope", "openid")
            put("redirect_uri", redirectUri)
            put("state", state)
            put("nonce", nonce)
            put("code_challenge", challenge(codeVerifier))
            put("code_challenge_method", "S256")
            if (registration) put("prompt", "create")
        }
        val url = UriComponentsBuilder.fromUriString("${properties.issuer}/protocol/openid-connect/auth")
            .apply { parameters.keys.forEach { queryParam(it, "{$it}") } }
            .encode()
            .buildAndExpand(parameters)
            .toUriString()
        return BrowserLogin(url, state, nonce, codeVerifier)
    }

    /**
     * Redeem the authorization code and verify the ID token.
     *
     * @param code        one-time code.
     * @param redirectUri callback address used in [begin].
     * @param login       secrets generated in [begin].
     *
     * @return tokens, [AuthResult.LoginExpired] when the code or the nonce does
     * not fit, or the outcome of the first sign-in.
     */
    override fun complete(code: String, redirectUri: String, login: BrowserLogin): AuthResult =
        request("code exchange", AuthResult.Unavailable, ::grantRefusal) {
            val response = client.tokens(
                "authorization_code",
                "code" to code,
                "redirect_uri" to redirectUri,
                "code_verifier" to login.codeVerifier,
            )
            val identity = response.idToken?.let { tokenVerifier.verifyIdToken(it, login.nonce) }
            if (identity == null) AuthResult.LoginExpired else signIn(identity, response)
        }

    /**
     * Account console of the realm.
     *
     * @return URL on [KeycloakProperties.publicUrl].
     */
    override fun accountUrl(): String = "${properties.issuer}/account"

    /**
     * Exchange username and password for tokens with the direct access grant.
     *
     * @param username login name.
     * @param password plaintext password, forwarded and not stored.
     *
     * @return tokens, [AuthResult.PasswordIncorrect], or [AuthResult.AccountRestricted]
     * when the account exists but may not sign in this way.
     */
    override fun login(username: String, password: String): AuthResult =
        request("password login", AuthResult.Unavailable, ::loginRefusal) {
            val response = client.tokens("password", "username" to username, "password" to password)
            val identity = tokenVerifier.verifyAccessToken(response.accessToken)
            if (identity == null) AuthResult.Unavailable else signIn(identity, response)
        }

    /**
     * Create an account through the Admin API, then sign in.
     *
     * The name of a person who has not been migrated to Keycloak yet is refused
     * before anything is created: the new account would block the migration.
     *
     * @param username new login; must match [UsernameRules].
     * @param password plaintext password checked by the realm's policy.
     *
     * @return tokens or the reason Keycloak refused the account.
     */
    override fun register(username: String, password: String): AuthResult {
        if (!UsernameRules.isValid(username)) return AuthResult.InvalidUsername
        if (identityRepository.existsByUsername(username)) return AuthResult.UsernameTaken

        val refusal = request<AuthResult?>("registration", AuthResult.Unavailable, ::registrationRefusal) {
            client.createUser(username, password)
            null
        }
        return refusal ?: login(username, password)
    }

    /**
     * Mail a password-reset link when the account exists and has an address.
     *
     * @param username login name.
     */
    override fun requestPasswordReset(username: String) {
        val mailed = request("password reset", null, { null }) {
            client.mailPasswordReset(username)
        }
        log.info(AppMarkers.AUTH) { "keycloak password reset mailed=${mailed == true}" }
    }

    /**
     * Prolong a session.
     *
     * @param refreshToken token issued earlier; Keycloak accepts it until the session ends.
     *
     * @return new `(access, refresh)` pair, or [AuthResult.LoginExpired] once the session is over.
     */
    override fun refresh(refreshToken: String): AuthResult =
        request("refresh", AuthResult.Unavailable, ::grantRefusal) {
            client.tokens("refresh_token", "refresh_token" to refreshToken).pair()
                ?.let { AuthResult.Success(it) }
                ?: AuthResult.LoginExpired
        }

    /**
     * End the Keycloak session, so the next login asks for credentials again.
     *
     * @param refreshToken token of the session.
     */
    override fun logout(refreshToken: String) {
        request("logout", Unit, { }) { client.logout(refreshToken) }
    }

    /**
     * Verify an access token and find the person who signed in with this account.
     *
     * @param token access JWT.
     *
     * @return username from the token and the person id, or `null`.
     */
    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? {
        val identity = tokenVerifier.verifyAccessToken(token) ?: return null
        val person = identityRepository.findPerson(identity.subject)
        if (person == null) {
            log.warn(AppMarkers.AUTH) { "token of an account without person" }
            return null
        }
        return identity.username to person.id
    }

    /**
     * Find or create the person behind an account.
     *
     * The Keycloak session of a refused account is ended, otherwise the browser
     * would return to it silently and could never offer another one.
     */
    private fun signIn(identity: Identity, response: TokenResponse): AuthResult {
        val tokens = response.pair() ?: return AuthResult.Unavailable
        if (signInService(identity) == null) {
            logout(tokens.second)
            return AuthResult.UsernameTaken
        }
        return AuthResult.Success(tokens)
    }

    private fun TokenResponse.pair(): Pair<String, String>? = refreshToken?.let { accessToken to it }

    /**
     * Tell a finished session from a refusal that has nothing to do with it, such
     * as a wrong client secret or too many requests.
     */
    private fun grantRefusal(rejection: KeycloakRejection): AuthResult =
        if (rejection.error.startsWith("invalid_grant")) AuthResult.LoginExpired else AuthResult.Unavailable

    private fun loginRefusal(rejection: KeycloakRejection): AuthResult = when {
        !rejection.error.startsWith("invalid_grant") -> AuthResult.Unavailable
        "Invalid user credentials" in rejection.error -> AuthResult.PasswordIncorrect
        else -> AuthResult.AccountRestricted
    }

    private fun registrationRefusal(rejection: KeycloakRejection): AuthResult = when {
        rejection.status == HTTP_CONFLICT -> AuthResult.UsernameTaken
        rejection.field == "username" -> AuthResult.InvalidUsername
        rejection.error.startsWith("invalidPassword") -> AuthResult.PasswordTooWeak
        else -> AuthResult.Unavailable
    }

    private fun <T> request(
        action: String,
        unavailable: T,
        refused: (KeycloakRejection) -> T,
        call: () -> T,
    ): T = try {
        call()
    } catch (rejection: KeycloakRejection) {
        log.warn(AppMarkers.AUTH) { "keycloak refused $action: ${rejection.message}" }
        refused(rejection)
    } catch (error: RestClientException) {
        log.error(AppMarkers.AUTH, error) { "keycloak unavailable during $action" }
        unavailable
    }

    private fun secret(): String = encode(ByteArray(SECRET_BYTES).also(random::nextBytes))

    private fun challenge(codeVerifier: String): String =
        encode(MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII)))

    private fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private companion object {
        const val SECRET_BYTES = 32
        const val HTTP_CONFLICT = 409
    }
}
