package tk.vhhg.choredebt.model

/**
 * Represents one candidate for fair chore assignment.
 *
 * `score` is [ChoreRules.fairnessScore] of `doneCount`,
 * `daysMissed`, and `missPrice`. Lower scores are preferred.
 *
 */
data class FairnessCandidate(
    val personId: PersonId,
    val doneCount: Int,
    val daysMissed: Int,
    val missPrice: Int,
) {
    val score: Double get() = ChoreRules.fairnessScore(doneCount, daysMissed, missPrice)
}
