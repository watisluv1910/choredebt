package tk.vhhg.choredebt.model

/**
 * Defines allowed login usernames.
 *
 * A username must match `^[A-Za-z0-9._][A-Za-z0-9._-]*$`: ASCII letters,
 * digits, `.`, and `_` in every position; `-` is allowed after
 * the first character. Empty strings and other scripts are rejected.
 *
 */
object UsernameRules {
    private val USERNAME_PATTERN = Regex("""^[A-Za-z0-9._][A-Za-z0-9._-]*$""")

    /**
     * Tell whether `username` is syntactically valid.
     *
     * @param username candidate login name.
     *
     * @return `true` if `username` matches the allowed pattern.
     */
    fun isValid(username: String): Boolean = USERNAME_PATTERN.matches(username)
}
