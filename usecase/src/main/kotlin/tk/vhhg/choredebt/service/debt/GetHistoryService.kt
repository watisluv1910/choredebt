package tk.vhhg.choredebt.service.debt

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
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

    private val log = KotlinLogging.logger {}

    companion object {

        /**
         * Default look-back window in days when `days` is omitted.
         */
        const val DEFAULT_HISTORY_LENGTH = 1L

        /**
         * Longest accepted look-back window in days.
         */
        const val MAX_HISTORY_LENGTH = 3650L
    }

    /**
     * List operations in the actor's group at or after a look-back instant.
     *
     * The cutoff is `now` minus `days`, or minus `historyLength`
     * (default [DEFAULT_HISTORY_LENGTH]) when `days` is `null`. The window is
     * kept within `1..`[MAX_HISTORY_LENGTH] days.
     *
     * @param personId member whose group history is requested.
     * @param days     optional look-back in days; `null` uses the default window.
     *
     * @return matching operations, or an empty list if the person has no group.
     */
    @Transactional
    operator fun invoke(personId: PersonId, days: Long?): List<DebtOperation> {
        val groupId = personRepository[personId]?.groupId ?: return emptyList()
        LogContext.setGroup(groupId)
        val window = (days ?: historyLength).coerceIn(1L, MAX_HISTORY_LENGTH)
        val afterDate =
            Instant.now().minus(window, ChronoUnit.DAYS)
        val ops = debtRepository.getHistoryAtAndAfter(afterDate, groupId)
        log.debug(AppMarkers.HISTORY) {
            "history-flat person=${personId.value} days=$window ops=${ops.size}"
        }
        return ops
    }
}
