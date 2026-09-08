package tk.vhhg.choredebt.model

/**
 * Represents one row of the chore completion leaderboard.
 *
 * `doneCount` is how many times `personName` completed `choreName`.
 *
 */
data class ChoreLeaderboardEntry(
    val choreName: String,
    val personName: String,
    val doneCount: Int,
)
