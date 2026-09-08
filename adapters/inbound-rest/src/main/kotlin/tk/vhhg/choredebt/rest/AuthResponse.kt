package tk.vhhg.choredebt.rest

/**
 * Token pair returned by `POST /auth/login`, `/register`, `/restore`, and
 * `/refresh`.
 *
 * @param accessToken  JWT used as `Authorization: Bearer`.
 * @param refreshToken token exchanged at `POST /auth/refresh`.
 */
data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
)
