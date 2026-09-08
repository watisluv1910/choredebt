package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.PersonId

/**
 * Authentication port for login, registration, password restore, and tokens.
 *
 * Application services and inbound adapters use this contract; adapters
 * implement credential checks and token issuance.
 * Successful [tokens][AuthResult.Success.tokens] are
 * `(accessToken, refreshToken)`.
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
     *         [AuthResult.UsernameDoesNotExist] or
     *         [AuthResult.PasswordIncorrect].
     */
    fun login(username: String, password: String): AuthResult

    /**
     * Register a new account.
     *
     * A `null` `groupPassword` creates a new group; a non-null value
     * joins the existing group that currently uses that join code.
     *
     * @param username      new account username.
     * @param password      plaintext password to store (hashed by the adapter).
     * @param groupPassword join code of an existing group, or `null` to
     *                      create a new group.
     *
     * @return [AuthResult.Success] with a token pair, or a failure such as
     *         [AuthResult.InvalidUsername], [AuthResult.UsernameTaken],
     *         or [AuthResult.GroupCodeIncorrect].
     */
    fun register(
        username: String,
        password: String,
        groupPassword: String?
    ): AuthResult

    /**
     * Replace a user's password after proving group membership.
     *
     * @param username      account username.
     * @param newPassword   plaintext replacement password.
     * @param groupPassword current join code of the user's group.
     *
     * @return [AuthResult.Success] with a token pair, or a failure such as
     *         [AuthResult.UsernameDoesNotExist] or
     *         [AuthResult.GroupCodeIncorrect].
     */
    fun restorePassword(username: String, newPassword: String, groupPassword: String): AuthResult

    /**
     * Issue a new access/refresh pair from a refresh token.
     *
     * @param refreshToken current refresh token.
     *
     * @return `(accessToken, refreshToken)`, or `null` if the
     *         refresh token is invalid.
     */
    fun refresh(refreshToken: String): Pair<String, String>?

    /**
     * Read username and person id from an access token.
     *
     * @param token access token to parse.
     *
     * @return `(username, personId)`, or `null` if the token is
     *         invalid.
     */
    fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>?

}
