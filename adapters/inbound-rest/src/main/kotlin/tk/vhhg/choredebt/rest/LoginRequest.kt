package tk.vhhg.choredebt.rest

/**
 * JSON body for `POST /auth/login`.
 *
 * @param username account name.
 * @param password plaintext password.
 */
data class LoginRequest(
    val username: String,
    val password: String,
)
