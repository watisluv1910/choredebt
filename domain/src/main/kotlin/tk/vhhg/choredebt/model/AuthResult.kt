package tk.vhhg.choredebt.model

/**
 * Defines the outcome of login or registration.
 */
sealed interface AuthResult {
    /**
     * Represents rejection because the username fails [UsernameRules].
     */
    data object InvalidUsername : AuthResult

    /**
     * Represents rejection because the username is already taken.
     */
    data object UsernameTaken : AuthResult

    /**
     * Represents rejection because the username or the password does not match.
     */
    data object PasswordIncorrect : AuthResult

    /**
     * Represents rejection because the password does not satisfy the provider's policy.
     */
    data object PasswordTooWeak : AuthResult

    /**
     * Represents rejection because the account is disabled or has to be completed in the browser.
     */
    data object AccountRestricted : AuthResult

    /**
     * Represents a login that was started elsewhere, expired, or was already used.
     */
    data object LoginExpired : AuthResult

    /**
     * Represents a failure to reach the identity provider.
     */
    data object Unavailable : AuthResult

    /**
     * Represents successful authentication.
     *
     * `tokens` is `Pair(accessToken, refreshToken)`.
     *
     */
    data class Success(val tokens: Pair<String, String>) : AuthResult
}
