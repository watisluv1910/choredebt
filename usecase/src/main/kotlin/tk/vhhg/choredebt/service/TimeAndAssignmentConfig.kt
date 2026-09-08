package tk.vhhg.choredebt.service

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import tk.vhhg.choredebt.model.FairnessCandidate
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AssigneePicker
import java.time.Clock

/**
 * Coordinates the UTC clock and primary [AssigneePicker] beans used by chore assignment.
 */
@Configuration
class TimeAndAssignmentConfig {
    /**
     * Provide a UTC clock for due dates, missed-day increments, and reminders.
     *
     * @return the JVM system UTC clock.
     */
    @Bean
    fun clock(): Clock = Clock.systemUTC()

    /**
     * Provide the primary [AssigneePicker] used when assigning chores.
     *
     * Breaks fairness-score ties uniformly at random rather than taking the first candidate.
     *
     * @return a [RandomTiedAssigneePicker].
     */
    @Bean
    @Primary
    fun assigneePicker(): AssigneePicker = RandomTiedAssigneePicker()
}

/**
 * Assignee picker that selects among [FairnessCandidate]s with the lowest fairness score,
 * breaking ties at random.
 *
 * The fairness score is [FairnessCandidate.score]: fewer completions and more
 * missed days (relative to miss price) produce a lower score and are preferred.
 *
 */
class RandomTiedAssigneePicker : AssigneePicker {
    /**
     * Pick one person among candidates that share the minimum [fairness score][FairnessCandidate.score].
     *
     * @param candidates people eligible for the chore, each carrying a fairness score.
     *
     * @return the chosen [PersonId], or `null` when `candidates` is empty.
     */
    override fun pick(candidates: List<FairnessCandidate>): PersonId? {
        if (candidates.isEmpty()) return null
        val min = candidates.minOf { it.score }
        return candidates.filter { it.score == min }.random().personId
    }
}
