package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryPage
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant

interface DebtRepository {

    fun getHistoryAtAndAfter(
        afterDate: Instant,
        groupId: GroupId
    ): List<DebtOperation>

    /**
     * Cursor-paginated history keyed by **transaction**, not by individual operation.
     *
     * [cursor] is a [tk.vhhg.choredebt.model.HistoryTransaction.transactionId] (or `null` for
     * the first page). Returned [HistoryPage.nextCursor] is likewise a `transactionId`.
     * [limit] counts transactions; operations that share a `transactionId` are grouped into
     * one [tk.vhhg.choredebt.model.HistoryTransaction].
     */
    fun getHistoryPage(
        groupId: GroupId,
        cursor: Long?,
        limit: Int,
    ): HistoryPage

    fun getGroupBalance(personId: PersonId, groupId: GroupId): List<Balance>

    /**
     * Persists one directed obligation. Callers must pass [personId]/[obligorId] ordered so
     * `personId < obligorId` (same as [DebtOperation.person1]/[DebtOperation.person2]).
     *
     * Sign of [amount] encodes who owes whom:
     * - `amount > 0` → obligor owes personId (`lender = person1`, `obligor = person2`)
     * - `amount < 0` → personId owes obligor (`lender = person2`, `obligor = person1`)
     */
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

    /** All operations of one transaction, or empty if none. */
    fun getTransaction(groupId: GroupId, transactionId: Long): List<DebtOperation>

    fun removeTransaction(transactionId: Long, groupId: GroupId)

}
