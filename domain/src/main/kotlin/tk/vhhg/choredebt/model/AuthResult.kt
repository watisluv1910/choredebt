package tk.vhhg.choredebt.model

/**
 * Defines the outcome of login, registration, or password restore.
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
     * Represents rejection because no person exists for the username.
     */
    data object UsernameDoesNotExist : AuthResult

    /**
     * Represents rejection because the password does not match.
     */
    data object PasswordIncorrect : AuthResult

    /**
     * Represents rejection because the household join code is wrong.
     */
    data object GroupCodeIncorrect : AuthResult

    /**
     * Represents successful authentication.
     *
     * `tokens` is `Pair(accessToken, refreshToken)`.
     *
     */
    data class Success(val tokens: Pair<String, String>) : AuthResult
}
