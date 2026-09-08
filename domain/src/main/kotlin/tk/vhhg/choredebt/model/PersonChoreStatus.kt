package tk.vhhg.choredebt.model

/**
 * Represents a person’s assignment participation across chores in a group.
 *
 * `active` is the person's group-wide chore participation preference,
 * independent of their current responsibilities.
 *
 * `statusLabel` is that Russian UI label.
 *
 */
data class PersonChoreStatus(
    val person: Person,
    val active: Boolean,
) {
    /** Russian UI label for Thymeleaf (`p.statusLabel`). */
    @Suppress("unused")
    val statusLabel: String = when (active) {
        true -> "активен"
        false -> "неактивен"
    }
}
