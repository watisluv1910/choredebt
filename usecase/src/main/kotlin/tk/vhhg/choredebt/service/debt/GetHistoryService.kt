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
 * Date-windowed history of individual [DebtOperation]s (Telegram `/history`).
 */
@Service
class GetHistoryService(
    private val debtRepository: DebtRepository,
    private val personRepository: PersonRepository,
    private val historyLength: Long = DEFAULT_HISTORY_LENGTH,
) {
    companion object {
        const val DEFAULT_HISTORY_LENGTH = 1L
    }

    @Transactional
    operator fun invoke(personId: PersonId, days: Long?): List<DebtOperation> {
        val groupId = personRepository[personId]?.groupId ?: return emptyList()
        val afterDate =
            Instant.now().minus(days ?: historyLength, ChronoUnit.DAYS)
        return debtRepository.getHistoryAtAndAfter(afterDate, groupId)
    }
}
