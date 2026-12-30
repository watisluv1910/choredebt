package tk.vhhg.choredebt.model

/**
 * Represents an account of the external identity provider.
 *
 * - `subject` – stable account id; unlike the username it never changes.
 * - `username` – login name.
 * - `name` – how the person wants to be called; the username when the account
 *   has no name.
 *
 */
data class Identity(
    val subject: String,
    val username: String,
    val name: String,
)
