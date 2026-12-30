package tk.vhhg.choredebt.db

import jakarta.persistence.EntityManager
import org.springframework.data.domain.Limit
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.db.entity.DebtOperationEntity
import tk.vhhg.choredebt.db.entity.toPerson
import tk.vhhg.choredebt.db.mapper.toDebtOperation
import tk.vhhg.choredebt.model.*
import tk.vhhg.choredebt.port.DebtRepository
import java.time.Instant

/**
 * JPA implementation of [DebtRepository].
 *
 * Persists directed debt rows on `debts`, maps them with
 * `toDebtOperation()`, and aggregates pairwise balances in cents.
 * `createdAt` is stored as Unix seconds
 * ([Instant.toEpochMilli] divided by [MILLI_DIVISOR]).
 *
 */
@Repository
class DebtRepositoryImpl(
    private val debtJpaRepository: DebtJpaRepository,
    val personJpaRepository: PersonJpaRepository,
    private val entityManager: EntityManager,
) : DebtRepository {
    companion object {
        /** Bit width used to pack two person ids into one map key. */
        const val INT_SIZE_IN_BITS = 32
        /** Divides epoch milliseconds to persist `created_at` as Unix seconds. */
        const val MILLI_DIVISOR = 1000
        private const val BALANCE_LOCK_NAMESPACE = 1_128_813_128
    }

    /**
     * Operations in the group whose stored `createdAt` is at or after `afterDate`.
     *
     * @param afterDate inclusive lower bound, converted with [serialize].
     * @param groupId   group whose rows are returned.
     *
     * @return matching operations mapped to [DebtOperation].
     */
    override fun getHistoryAtAndAfter(
        afterDate: Instant,
        groupId: GroupId
    ): List<DebtOperation> {
        return debtJpaRepository
            .findByGroupIdAndCreatedAtGreaterThanEqualOrderByIdAsc(
                groupId.value,
                afterDate.serialize()
            )
            .map(DebtOperationEntity::toDebtOperation)
    }

    /**
     * Cursor-paginated history grouped by transaction id, newest first.
     *
     * Loads `limit + 1` distinct transaction ids with
     * `transactionId < cursor` (or the latest ids when `cursor` is
     * `null`), then hydrates each id into a [HistoryTransaction].
     * [HistoryPage.nextCursor] is the last kept transaction id when another
     * page exists.
     *
     * @param groupId group whose history is paged.
     * @param cursor  exclusive upper bound on `transactionId`, or `null` for the first page.
     * @param limit   maximum number of transactions on this page.
     *
     * @return page of transactions and the next cursor, if any.
     */
    override fun getHistoryPage(
        groupId: GroupId,
        cursor: Long?,
        limit: Int,
    ): HistoryPage = getFilteredHistoryPage(groupId, cursor, limit, HistoryPageFilter.NONE)

    /**
     * Cursor-paginated history that applies [filter] in SQL.
     *
     * Loads `limit + 1` matching transaction ids with
     * `transactionId < cursor` (or the latest ids when `cursor` is
     * `null`), then hydrates each id into a [HistoryTransaction].
     *
     * @param groupId group whose history is paged.
     * @param cursor  exclusive upper bound on `transactionId`, or `null` for the first page.
     * @param limit   maximum number of transactions on this page.
     * @param filter  author, participant, and `createdAt` bounds.
     *
     * @return page of transactions and the next cursor, if any.
     */
    override fun getFilteredHistoryPage(
        groupId: GroupId,
        cursor: Long?,
        limit: Int,
        filter: HistoryPageFilter,
    ): HistoryPage {
        val participantIds = filter.participantIds.ifEmpty { setOf(-1) }
        val ids = debtJpaRepository.findTransactionIdsForHistory(
            groupId.value,
            cursor,
            filter.from?.serialize(),
            filter.toInclusive?.serialize(),
            filter.authorId,
            filter.participantIds.isNotEmpty(),
            participantIds,
            Limit.of(limit + 1),
        )

        val hasMore = ids.size > limit
        val keptIds = ids.take(limit)
        if (keptIds.isEmpty()) {
            return HistoryPage(items = emptyList(), nextCursor = null)
        }

        val opsByTxId = debtJpaRepository
            .findByGroupIdAndTransactionIdIn(groupId.value, keptIds)
            .map(DebtOperationEntity::toDebtOperation)
            .groupBy { it.transactionId }

        val items = keptIds.mapNotNull { txId ->
            val ops = opsByTxId[txId] ?: return@mapNotNull null
            val ordered = ops.sortedBy { it.id }
            val head = ordered.first()
            HistoryTransaction(
                transactionId = txId,
                reason = head.reason,
                createdAt = head.createdAt,
                operations = ordered,
            )
        }

        val nextCursor = if (hasMore) keptIds.lastOrNull() else null
        return HistoryPage(items = items, nextCursor = nextCursor)
    }

    /**
     * Pairwise balances for every distinct member pair in the group.
     *
     * Pairs with no rows default to `0` cents. Person ids are packed into a
     * lookup key with [INT_SIZE_IN_BITS]. Results are sorted so balances
     * where `personId` currently owes the other person appear first.
     *
     * @param personId viewer used only to order the list.
     * @param groupId  group whose members and debt sums are included.
     *
     * @return one [Balance] per unordered pair of distinct members, with
     * `person1.id < person2.id`.
     */
    override fun getGroupBalance(
        personId: PersonId,
        groupId: GroupId
    ): List<Balance> {
        val existingBalances = debtJpaRepository
            .findGroupBalance(groupId.value)
            .associate {
                it.getPerson1().toLong() shl
                        INT_SIZE_IN_BITS or it.getPerson2()
                    .toLong() to it.getAmount()
            }
        val people = personJpaRepository.findByGroupIdOrderByIdAsc(groupId.value)
        val result = mutableListOf<Balance>()
        for (i in 0 until people.size) {
            for (j in i until people.size) {
                if (i == j) continue
                val key = people[i].id.toLong() shl
                        INT_SIZE_IN_BITS or people[j].id.toLong()
                result += Balance(
                    person1 = people[i].toPerson(),
                    person2 = people[j].toPerson(),
                    amount = existingBalances[key] ?: 0L
                )
            }
        }
        result.sortWithPersonFirst(personId)
        return result
    }

    private fun MutableList<Balance>.sortWithPersonFirst(id: PersonId) {
        sortBy { balance ->
            if (balance.amount > 0L && balance.person2.id == id) -1
            else if (balance.amount < 0L && balance.person1.id == id) -1
            else 0
        }
    }

    /**
     * Persist one directed debt operation.
     *
     * Callers must pass `personId` / `obligorId` ordered so
     * `personId < obligorId`. Sign of `amount` encodes who owes whom.
     * `hasCorrespondingDebt` is accepted to match [DebtRepository]
     * and is not stored on the row.
     *
     * @param personId             first person of the ordered pair (`lender` column).
     * @param obligorId            second person of the ordered pair (`obligor` column).
     * @param amount               signed amount in cents.
     * @param reason               free-text reason stored on the row.
     * @param type                 persisted as [OperationType.str].
     * @param txId                 shared `operation_id` / transaction id.
     * @param groupId              owning group.
     * @param createdAt            stored as Unix seconds via [serialize].
     * @param hasCorrespondingDebt unused by this adapter.
     * @param createdBy            stored as `created_by`; `null` for automatic fines.
     *
     * @return saved operation, or `null` if either person id is unknown.
     */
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
        val person1 = personJpaRepository.findByIdOrNull(personId.value)
        val person2 = personJpaRepository.findByIdOrNull(obligorId.value)
        if (person1 == null || person2 == null) return null
        val op = DebtOperationEntity(
            person1 = person1,
            person2 = person2,
            amount = amount,
            reason = reason,
            operationType = type.str,
            transactionId = txId,
            groupId = groupId.value,
            createdAt = createdAt.serialize(),
            createdBy = createdBy?.value,
        )
        return debtJpaRepository.save(op).toDebtOperation()
    }

    /**
     * Take a transaction-scoped advisory lock on the group's balances.
     *
     * Two replicas recording operations for the same pair would otherwise both
     * read the old balance and store a repayment as a second debt.
     *
     * @param groupId group whose writers are serialized.
     */
    override fun lockBalances(groupId: GroupId) {
        entityManager.createNativeQuery("SELECT 1 FROM pg_advisory_xact_lock(:namespace, :groupId)")
            .setParameter("namespace", BALANCE_LOCK_NAMESPACE)
            .setParameter("groupId", groupId.value)
            .resultList
    }

    /**
     * Next unused transaction id from `debt_operation_id_seq`.
     *
     * @param groupId unused; ids are allocated from a global sequence.
     *
     * @return the next sequence value.
     */
    override fun getNextTransactionId(groupId: GroupId): Long {
        val value = entityManager
            .createNativeQuery("SELECT nextval('debt_operation_id_seq')")
            .singleResult as Number
        return value.toLong()
    }

    /**
     * Highest `operation_id` already stored for the group.
     *
     * @param groupId group to inspect.
     *
     * @return max transaction id, or `0` when the group has no rows.
     */
    override fun getLastTransactionId(groupId: GroupId): Long {
        return debtJpaRepository.findLatestTransactionId(groupId.value)
    }

    /**
     * All operations that share the group's current last transaction id.
     *
     * @param groupId group to inspect.
     *
     * @return operations of that transaction, possibly empty.
     */
    override fun getLastTransaction(groupId: GroupId): List<DebtOperation> {
        return debtJpaRepository
            .findByGroupIdAndTransactionIdOrderByIdAsc(
                groupId.value,
                getLastTransactionId(groupId)
            )
            .map(DebtOperationEntity::toDebtOperation)
    }

    /**
     * All operations of the latest transaction that is not a fine.
     *
     * @param groupId group to inspect.
     *
     * @return operations of that transaction, possibly empty.
     */
    override fun getLastManualTransaction(groupId: GroupId): List<DebtOperation> =
        getTransaction(groupId, debtJpaRepository.findLatestManualTransactionId(groupId.value))

    /**
     * All operations of one transaction in the group.
     *
     * @param groupId       owning group.
     * @param transactionId `operation_id` to load.
     *
     * @return matching operations, or empty if none.
     */
    override fun getTransaction(
        groupId: GroupId,
        transactionId: Long,
    ): List<DebtOperation> {
        return debtJpaRepository
            .findByGroupIdAndTransactionIdOrderByIdAsc(groupId.value, transactionId)
            .map(DebtOperationEntity::toDebtOperation)
    }

    /**
     * Delete every row in the group that shares `transactionId`.
     *
     * @param transactionId `operation_id` to remove.
     * @param groupId       owning group.
     */
    override fun removeTransaction(
        transactionId: Long,
        groupId: GroupId
    ) {
        debtJpaRepository.deleteByTransactionIdAndGroupId(
            transactionId,
            groupId.value
        )
    }

    /**
     * Persistable Unix-second timestamp used on `debts.created_at`.
     *
     * @return [Instant.toEpochMilli] divided by [MILLI_DIVISOR].
     */
    fun Instant.serialize() = this.toEpochMilli()/MILLI_DIVISOR
}
