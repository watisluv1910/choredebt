package tk.vhhg.choredebt.rest

data class RestoreRequest(
    val username: String,
    val password: String,
    val groupPassword: String,
)
