package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository

@Service
class GetBalanceService(
    private val debtRepository: DebtRepository,
    private val personRepository: PersonRepository,
) {

    @Transactional
    operator fun invoke(personId: PersonId): List<Balance> {
        val groupId = personRepository[personId]?.groupId ?: return emptyList()
        return debtRepository.getGroupBalance(personId, groupId)
    }
}
