package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Application service that loads a date-windowed history of individual [DebtOperation]s
 * for Telegram `/history`.
 */
@Service
class GetHistoryService(
    private val debtRepository: DebtRepository,
    private val personRepository: PersonRepository,
    private val historyLength: Long = DEFAULT_HISTORY_LENGTH,
) {
    companion object {
        /**
         * Default look-back window in days when `days` is omitted.
         */
        const val DEFAULT_HISTORY_LENGTH = 1L
    }

    /**
     * List operations in the actor's group at or after a look-back instant.
     *
     * The cutoff is `now` minus `days`, or minus `historyLength`
     * (default [DEFAULT_HISTORY_LENGTH]) when `days` is `null`.
     *
     * @param personId member whose group history is requested.
     * @param days     optional look-back in days; `null` uses the default window.
     *
     * @return matching operations, or an empty list if the person has no group.
     */
    @Transactional
    operator fun invoke(personId: PersonId, days: Long?): List<DebtOperation> {
        val groupId = personRepository[personId]?.groupId ?: return emptyList()
        val afterDate =
            Instant.now().minus(days ?: historyLength, ChronoUnit.DAYS)
        return debtRepository.getHistoryAtAndAfter(afterDate, groupId)
    }
}
