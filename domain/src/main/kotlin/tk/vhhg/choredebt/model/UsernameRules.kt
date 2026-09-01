package tk.vhhg.choredebt.model

object UsernameRules {
    private val USERNAME_PATTERN = Regex("""^[A-Za-z0-9._][A-Za-z0-9._-]*$""")

    fun isValid(username: String): Boolean = USERNAME_PATTERN.matches(username)
}
