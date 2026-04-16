package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.Transaction

@Service
class SplitDebtService(private val eachOwe: EachOweService) {

    @Transactional
    operator fun invoke(
        personId: PersonId,
        obligors: List<PersonId>,
        amount: Long,
        reason: String
    ): Transaction? {
        val splitAmount = amount / obligors.size +
                if (amount % obligors.size == 0L) 0L else 1L
        return eachOwe(
            personId,
            obligors,
            splitAmount,
            reason
        )?.copy(totalAmount = amount)
    }

}
