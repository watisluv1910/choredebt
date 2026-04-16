package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant

interface DebtRepository {

    fun getHistoryAtAndAfter(
        afterDate: Instant,
        groupId: GroupId
    ): List<DebtOperation>

    fun getGroupBalance(personId: PersonId, groupId: GroupId): List<Balance>

    fun addDebt(
        personId: PersonId,
        obligorId: PersonId,
        amount: Long,
        reason: String,
        type: OperationType,
        txId: Long,
        groupId: GroupId,
        createdAt: Instant,
        hasCorrespondingDebt: Boolean = false
    ): DebtOperation?

    fun getNextTransactionId(groupId: GroupId): Long

    fun getLastTransactionId(groupId: GroupId): Long

    fun getLastTransaction(groupId: GroupId): List<DebtOperation>

    fun removeTransaction(transactionId: Long, groupId: GroupId)

}
