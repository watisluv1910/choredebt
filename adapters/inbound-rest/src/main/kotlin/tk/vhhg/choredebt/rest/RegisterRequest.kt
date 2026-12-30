package tk.vhhg.choredebt.rest

/**
 * JSON body for `POST /auth/register`.
 *
 * @param username account name.
 * @param password plaintext password.
 */
data class RegisterRequest(
    val username: String,
    val password: String,
)
