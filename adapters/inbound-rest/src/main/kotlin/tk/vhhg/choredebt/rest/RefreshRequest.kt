package tk.vhhg.choredebt.rest

/**
 * JSON body for `POST /auth/refresh`.
 *
 * @param refreshToken previously issued refresh token.
 */
data class RefreshRequest(
    val refreshToken: String,
)
