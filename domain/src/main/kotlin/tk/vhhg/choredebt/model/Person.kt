package tk.vhhg.choredebt.model

/**
 * Represents a group member.
 *
 * Construction requires a non-blank `name`. Non-obvious fields:
 *
 * - `dative` – Russian dative form of the name, used in “owes X” copy.
 * - `username` – login name at the identity provider; must satisfy [UsernameRules].
 * - `gender` – grammatical gender; defaults to [UNKNOWN][Gender.UNKNOWN].
 * - `choresActive` – whether this person may receive chore assignments.
 *
 */
data class Person(
    val id: PersonId,
    val name: String,
    val groupId: GroupId,
    val gender: Gender = Gender.UNKNOWN,
    val dative: String,
    val username: String,
    val choresActive: Boolean = true,
) {
    init {
        require(name.isNotBlank()) { "Name must not be blank ($this)" }
    }
}
