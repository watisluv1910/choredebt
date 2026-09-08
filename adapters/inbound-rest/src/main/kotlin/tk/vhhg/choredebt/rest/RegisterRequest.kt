package tk.vhhg.choredebt.rest

/**
 * JSON body for `POST /auth/register`.
 *
 * A `null` `groupPassword` creates a new group; a non-null value joins an existing one.
 *
 * @param username      account name.
 * @param password      plaintext password.
 * @param groupPassword optional disposable group join code.
 */
data class RegisterRequest(
    val username: String,
    val password: String,
    val groupPassword: String? = null,
)
