package tk.vhhg.choredebt.rest

data class RegisterRequest(
    val username: String,
    val password: String,
    val groupPassword: String? = null,
)
