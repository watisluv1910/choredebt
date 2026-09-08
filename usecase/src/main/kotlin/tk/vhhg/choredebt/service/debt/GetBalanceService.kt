package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository

/**
 * Application service that loads pairwise debt balances for a person's group.
 */
@Service
class GetBalanceService(
    private val debtRepository: DebtRepository,
    private val personRepository: PersonRepository,
) {

    /**
     * List [Balance] rows for every pair in the actor's group.
     *
     * @param personId member whose group balances are requested.
     *
     * @return balances, or an empty list if the person has no group.
     */
    @Transactional
    operator fun invoke(personId: PersonId): List<Balance> {
        val groupId = personRepository[personId]?.groupId ?: return emptyList()
        return debtRepository.getGroupBalance(personId, groupId)
    }
}
