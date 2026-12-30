package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.PersonId

/**
 * Authentication port for clients that collect credentials themselves, and for tokens.
 *
 * Accounts and passwords live in the external identity provider; adapters
 * forward the credentials and never store them.
 * Successful [tokens][AuthResult.Success.tokens] are
 * `(accessToken, refreshToken)`. Browsers use [BrowserLoginPort] instead.
 *
 */
interface AuthRepository {
    /**
     * Authenticate with username and password.
     *
     * @param username account username.
     * @param password plaintext password.
     *
     * @return [AuthResult.Success] with a token pair, or a failure such as
     *         [AuthResult.PasswordIncorrect] or [AuthResult.AccountRestricted].
     */
    fun login(username: String, password: String): AuthResult

    /**
     * Register a new account and sign it in.
     *
     * The person starts in a group of their own and joins others by invitation.
     *
     * @param username new account username.
     * @param password plaintext password.
     *
     * @return [AuthResult.Success] with a token pair, or a failure such as
     *         [AuthResult.InvalidUsername], [AuthResult.UsernameTaken],
     *         or [AuthResult.PasswordTooWeak].
     */
    fun register(username: String, password: String): AuthResult

    /**
     * Ask the provider to mail a password-reset link.
     *
     * Nothing is reported back, so callers cannot probe which accounts exist.
     *
     * @param username account username.
     */
    fun requestPasswordReset(username: String)

    /**
     * Issue a new access/refresh pair from a refresh token.
     *
     * @param refreshToken current refresh token.
     *
     * @return [AuthResult.Success] with a token pair, [AuthResult.LoginExpired]
     *         if the session is over, or [AuthResult.Unavailable] if it may
     *         still be alive but the provider did not answer.
     */
    fun refresh(refreshToken: String): AuthResult

    /**
     * End the provider session behind a refresh token.
     *
     * @param refreshToken current refresh token.
     */
    fun logout(refreshToken: String)

    /**
     * Read username and person id from an access token.
     *
     * @param token access token to parse.
     *
     * @return `(username, personId)`, or `null` if the token is
     *         invalid or nobody has signed in with this account yet.
     */
    fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>?

}
