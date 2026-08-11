package tk.vhhg.choredebt.rest

data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
)