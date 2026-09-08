package tk.vhhg.choredebt.rest

/**
 * JSON body for `POST /auth/restore`.
 *
 * @param username      account name.
 * @param password      new plaintext password.
 * @param groupPassword current disposable group join code.
 */
data class RestoreRequest(
    val username: String,
    val password: String,
    val groupPassword: String,
)
