package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.*
import tk.vhhg.choredebt.port.DebtRepository
import java.time.Instant

class MockDebtRepository(
    private val getGroupId: MutableMap<PersonId, GroupId>,
    private val personRepository: MockPersonRepository
) : DebtRepository {

    fun clear() {
        operations.clear()
        failAddDebt = false
    }
    private val operations = mutableListOf<DebtOperation>()

    override fun getHistoryAtAndAfter(
        afterDate: Instant,
        groupId: GroupId
    ): List<DebtOperation> {
        return operations.filter { it.createdAt.isAfter(afterDate) && it.groupId == groupId }
    }

    override fun getHistoryPage(
        groupId: GroupId,
        cursor: Long?,
        limit: Int,
    ): HistoryPage {
        val txIds = operations
            .filter { it.groupId == groupId }
            .map { it.transactionId }
            .distinct()
            .filter { cursor == null || it < cursor }
            .sortedDescending()
        val hasMore = txIds.size > limit
        val kept = if (hasMore) txIds.take(limit) else txIds
        val items = kept.map { txId ->
            val ops = operations.filter { it.transactionId == txId }.sortedBy { it.id }
            val head = ops.first()
            HistoryTransaction(txId, head.reason, head.createdAt, ops)
        }
        return HistoryPage(items = items, nextCursor = if (hasMore) kept.lastOrNull() else null)
    }

    /** Test helper: insert a row as-is (e.g. with [DebtOperation.cancelled] set). */
    fun seed(op: DebtOperation) {
        operations.add(op)
    }

    override fun getGroupBalance(
        personId: PersonId,
        groupId: GroupId
    ): List<Balance> {
        val zeroOps = mutableListOf<DebtOperation>()
            for (i in getGroupId) {
                for (j in getGroupId) {
                    if (i.key < j.key)
                    zeroOps += DebtOperation(
                        id = operations.size.toLong(),
                        person1 = personRepository[i.key],
                        person2 = personRepository[j.key],
                        amount = 0,
                        createdAt = Instant.now(),
                        groupId = i.value,
                        operationType = OperationType.DEBT,
                        transactionId = getNextTransactionId(i.value),
                        reason = "",
                        cancelled = null,
                    )
                }
            }
        return (operations + zeroOps).filter { it.groupId == groupId }.groupingBy {
            it.person1.id.value to it.person2.id.value
        }.fold(0L) { acc, e ->
            acc + e.amount
        }.map { (pair, amount) ->
            Balance(
                person1 = personRepository[PersonId(pair.first)],
                person2 = personRepository[PersonId(pair.second)],
                amount = amount,
            )
        }
    }

    /** When true, the next [addDebt] returns null so callers take the rollback path. */
    var failAddDebt: Boolean = false

    override fun addDebt(
        personId: PersonId,
        obligorId: PersonId,
        amount: Long,
        reason: String,
        type: OperationType,
        txId: Long,
        groupId: GroupId,
        createdAt: Instant,
        hasCorrespondingDebt: Boolean,
        createdBy: PersonId?,
    ): DebtOperation? {
        if (failAddDebt) return null
        val op = DebtOperation(
            id = operations.size.toLong(),
            person1 = personRepository[personId],
            person2 = personRepository[obligorId],
            amount = amount,
            createdAt = Instant.now(),
            groupId = getGroupId[personId]!!,
            operationType = type,
            transactionId = txId,
            reason = reason,
            hasCorrespondingDebt = hasCorrespondingDebt,
            createdBy = createdBy,
        )
        operations.add(op)
        return op
    }

    override fun getNextTransactionId(groupId: GroupId): Long {
        return getLastTransactionId(groupId) + 1
    }

    override fun getLastTransactionId(groupId: GroupId): Long {
        return operations.maxByOrNull { it.transactionId }?.transactionId ?: 0
    }

    override fun getLastTransaction(groupId: GroupId): List<DebtOperation> {
        val lastTxId = getLastTransactionId(groupId)
        return operations.filter { it.transactionId == lastTxId }
    }

    override fun getLastManualTransaction(groupId: GroupId): List<DebtOperation> {
        val manual = operations.filter { it.operationType != OperationType.CHORE }
        return manual.filter { op -> op.transactionId == manual.maxOf { it.transactionId } }
    }

    override fun getTransaction(groupId: GroupId, transactionId: Long): List<DebtOperation> =
        operations.filter { it.transactionId == transactionId && it.groupId == groupId }

    override fun removeTransaction(
        transactionId: Long,
        groupId: GroupId
    ) {
        operations.removeIf {
            it.transactionId == transactionId && it.groupId == groupId
        }
    }
}
