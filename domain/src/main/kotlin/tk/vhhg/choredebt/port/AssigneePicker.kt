package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.FairnessCandidate
import tk.vhhg.choredebt.model.PersonId

/**
 * Strategy port for choosing who should be assigned a chore.
 *
 * Application services pass the active [FairnessCandidate]s for one chore;
 * adapters (or in-process strategy objects) return a [PersonId].
 *
 */
fun interface AssigneePicker {
    /**
     * Choose an assignee from `candidates`.
     *
     * @param candidates people who may be assigned, typically the active
     *                   responsibilities for the chore.
     *
     * @return chosen person, or `null` if `candidates` is empty.
     */
    fun pick(candidates: List<FairnessCandidate>): PersonId?
}

/**
 * Deterministic [AssigneePicker] that selects the lowest
 * [score][FairnessCandidate.score], then the first remaining candidate.
 *
 * Used as the constructor default on assignment services so callers that do
 * not inject another picker (for example unit tests) still get a defined
 * choice.
 *
 */
object LowestScoreThenFirstPicker : AssigneePicker {
    /**
     * Pick the lowest-score candidate, breaking ties by list order.
     *
     * @param candidates people who may be assigned.
     *
     * @return [FairnessCandidate.personId] of the first candidate
     *         with the minimum score, or `null` if `candidates` is empty.
     */
    override fun pick(candidates: List<FairnessCandidate>): PersonId? {
        if (candidates.isEmpty()) return null
        val min = candidates.minOf { it.score }
        return candidates.filter { it.score == min }.first().personId
    }
}
