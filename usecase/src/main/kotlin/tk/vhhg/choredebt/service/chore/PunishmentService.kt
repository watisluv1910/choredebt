package tk.vhhg.choredebt.service.chore

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository
import java.time.Instant

@Service
class PunishmentService(
    private val debtRepository: DebtRepository,
    private val personRepository: PersonRepository
) {

    @Transactional
    operator fun invoke(
        punishedOne: PersonId,
        other: PersonId,
        amount: Long,
        reason: String
    ): DebtOperation? {
        val groupId = personRepository[punishedOne]?.groupId ?: return null
        val person1: PersonId
        val person2: PersonId
        val fixedAmount: Long
        if (other < punishedOne) {
            person1 = other
            person2 = punishedOne
            fixedAmount = amount
        } else {
            person1 = punishedOne
            person2 = other
            fixedAmount = -amount
        }
        return debtRepository.addDebt(
            personId = person1,
            obligorId = person2,
            amount = fixedAmount,
            reason = reason,
            type = OperationType.CHORE,
            txId = debtRepository.getNextTransactionId(groupId),
            groupId = groupId,
            createdAt = Instant.now(),
        )
    }
}
