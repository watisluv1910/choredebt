package tk.vhhg.choredebt.rest

/**
 * JSON body for `POST /auth/restore`.
 *
 * @param username account name.
 */
data class RestoreRequest(
    val username: String,
)
