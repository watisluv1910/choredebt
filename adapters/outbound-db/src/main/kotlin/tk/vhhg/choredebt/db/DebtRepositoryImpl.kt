package tk.vhhg.choredebt.db

import org.springframework.data.domain.Limit
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.db.entity.DebtOperationEntity
import tk.vhhg.choredebt.db.entity.toPerson
import tk.vhhg.choredebt.db.mapper.toDebtOperation
import tk.vhhg.choredebt.model.*
import tk.vhhg.choredebt.port.DebtRepository
import java.time.Instant

@Repository
class DebtRepositoryImpl(
    private val debtJpaRepository: DebtJpaRepository,
    val personJpaRepository: PersonJpaRepository
) : DebtRepository {
    companion object {
        const val INT_SIZE_IN_BITS = 32
        const val MILLI_DIVISOR = 1000
    }

    override fun getHistoryAtAndAfter(
        afterDate: Instant,
        groupId: GroupId
    ): List<DebtOperation> {
        return debtJpaRepository
            .findByGroupIdAndCreatedAtGreaterThanEqual(
                groupId.value,
                afterDate.serialize()
            )
            .map(DebtOperationEntity::toDebtOperation)
    }

    override fun getHistoryPage(
        groupId: GroupId,
        cursor: Long?,
        limit: Int,
    ): HistoryPage {
        val ids = debtJpaRepository.findTransactionIdsForHistory(
            groupId.value,
            cursor,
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

    override fun addDebt(
        personId: PersonId,
        obligorId: PersonId,
        amount: Long,
        reason: String,
        type: OperationType,
        txId: Long,
        groupId: GroupId,
        createdAt: Instant,
        hasCorrespondingDebt: Boolean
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
        )
        return debtJpaRepository.save(op).toDebtOperation()
    }

    override fun getNextTransactionId(groupId: GroupId): Long {
        return getLastTransactionId(groupId) + 1
    }

    override fun getLastTransactionId(groupId: GroupId): Long {
        return debtJpaRepository.findLatestTransactionId(groupId.value)
    }

    override fun getLastTransaction(groupId: GroupId): List<DebtOperation> {
        return debtJpaRepository
            .findByGroupIdAndTransactionId(
                groupId.value,
                getLastTransactionId(groupId)
            )
            .map(DebtOperationEntity::toDebtOperation)
    }

    override fun getTransaction(
        groupId: GroupId,
        transactionId: Long,
    ): List<DebtOperation> {
        return debtJpaRepository
            .findByGroupIdAndTransactionId(groupId.value, transactionId)
            .map(DebtOperationEntity::toDebtOperation)
    }

    override fun removeTransaction(
        transactionId: Long,
        groupId: GroupId
    ) {
        debtJpaRepository.deleteByTransactionIdAndGroupId(
            transactionId,
            groupId.value
        )
    }

    fun Instant.serialize() = this.toEpochMilli()/MILLI_DIVISOR
}
