package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.*
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.port.NoOpGroupDebtsChangedPort
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.notifyGroupDebtsChanged
import java.time.Instant
import kotlin.math.sign

@Service
class EachOweService(
    private val debtRepository: DebtRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupDebtsChangedPort = NoOpGroupDebtsChangedPort,
) {

    @Transactional
    operator fun invoke(
        personId: PersonId,
        obligors: List<PersonId>,
        amount: Long,
        reason: String
    ): Transaction? {
        if (amount == 0L) return Transaction(obligors.size, 0, 0, listOf())
        val groupId = personRepository[personId]?.groupId ?: return null
        val balances = collectBalances(personId, groupId)
        val result = mutableListOf<DebtOperation>()
        val txId = debtRepository.getNextTransactionId(groupId)
        val now = Instant.now()
        for (obligorId in obligors) {
            if (personId == obligorId) continue
            val minmax = minOf(personId, obligorId) to maxOf(personId, obligorId)
            val balance = balances[minmax] ?: 0
            val amount = if (personId < obligorId) amount else -amount
            if (balance == 0L || balance.sign == amount.sign) {
                result += debtRepository.addDebt(
                    minmax.first,
                    minmax.second,
                    amount,
                    reason,
                    OperationType.DEBT,
                    txId,
                    groupId,
                    now,
                ) ?: return rollback(txId, groupId)
                continue
            }
            val newBalance = balance + amount
            if (newBalance == 0L || newBalance.sign == balance.sign) {
                result += debtRepository.addDebt(
                    minmax.first,
                    minmax.second,
                    amount,
                    reason,
                    OperationType.RETURN,
                    txId,
                    groupId,
                    now,
                ) ?: return rollback(txId, groupId)
                continue
            }
            result += debtRepository.addDebt(
                minmax.first,
                minmax.second,
                -balance,
                reason,
                OperationType.RETURN,
                txId,
                groupId,
                now,
                true
            ) ?: return rollback(txId, groupId)
            result += debtRepository.addDebt(
                minmax.first,
                minmax.second,
                newBalance,
                reason,
                OperationType.DEBT,
                txId,
                groupId,
                now,
            ) ?: return rollback(txId, groupId)
        }
        if (result.isNotEmpty()) {
            notifyGroupDebtsChanged(liveUpdates, groupId)
        }
        return Transaction(obligors.size, amount*obligors.size, amount, result)
    }

    private fun collectBalances(
        personId: PersonId,
        groupId: GroupId
    ): Map<Pair<PersonId, PersonId>, Long> =
        debtRepository.getGroupBalance(personId, groupId)
            .fold(mutableMapOf()) { acc, (person1, person2, amount) ->
                acc[person1.id to person2.id] = amount
                acc
            }

    private fun rollback(txId: Long, groupId: GroupId): Transaction? {
        debtRepository.removeTransaction(txId, groupId)
        return null
    }
}
