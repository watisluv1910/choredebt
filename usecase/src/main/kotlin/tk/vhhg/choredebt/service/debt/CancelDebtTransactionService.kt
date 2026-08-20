package tk.vhhg.choredebt.service.debt

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.port.NoOpGroupDebtsChangedPort
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.notifyGroupDebtsChanged

@Service
class CancelDebtTransactionService(
    val debtRepository: DebtRepository,
    val personRepository: PersonRepository,
    private val liveUpdates: GroupDebtsChangedPort = NoOpGroupDebtsChangedPort,
) {
    @Transactional
    operator fun invoke(personId: PersonId): List<DebtOperation>? {
        val groupId = personRepository[personId]?.groupId ?: return null
        val tx: List<DebtOperation> = debtRepository.getLastTransaction(groupId)
        if (tx.isEmpty()) return null
        if (!personId.ownsTx(tx[0])) return null
        debtRepository.removeTransaction(tx[0].transactionId, groupId)
        notifyGroupDebtsChanged(liveUpdates, groupId)
        return tx
    }

    private fun PersonId.ownsTx(op1: DebtOperation): Boolean {
        if (op1.amount > 0 && op1.person1.id != this) return false
        if (op1.amount < 0 && op1.person2.id != this) return false
        return true
    }
}
