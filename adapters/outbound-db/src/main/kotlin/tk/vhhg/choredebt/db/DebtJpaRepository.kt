package tk.vhhg.choredebt.db

import org.springframework.data.domain.Limit
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.db.aggregate.BalanceAggregate
import tk.vhhg.choredebt.db.entity.DebtOperationEntity

@Repository
interface DebtJpaRepository : JpaRepository<DebtOperationEntity, Long> {
    fun findByGroupIdAndCreatedAtGreaterThanEqual(
        groupId: Int,
        afterDate: Long
    ): List<DebtOperationEntity>

    @Query("""
  SELECT d.transactionId FROM DebtOperationEntity d
  WHERE d.groupId = :groupId
    AND (:cursor IS NULL OR d.transactionId < :cursor)
  GROUP BY d.transactionId
  ORDER BY d.transactionId DESC
""")
    fun findTransactionIdsForHistory(
        groupId: Int,
        cursor: Long?,
        limit: Limit,
    ): List<Long>

    @Query("""
  SELECT d FROM DebtOperationEntity d
  WHERE d.groupId = :groupId AND d.transactionId IN :transactionIds
  ORDER BY d.transactionId DESC, d.id DESC
""")
    fun findByGroupIdAndTransactionIdIn(
        groupId: Int,
        transactionIds: Collection<Long>,
    ): List<DebtOperationEntity>

    @Query("""
SELECT d.person1.id as person1, d.person2.id as person2, SUM(d.amount) as amount
FROM DebtOperationEntity d WHERE d.groupId = :groupId
GROUP BY d.person1.id, d.person2.id ORDER BY d.person1.id, d.person2.id ASC
        """)
    fun findGroupBalance(groupId: Int): List<BalanceAggregate>

    @Query("SELECT COALESCE(MAX(d.transactionId), 0) FROM DebtOperationEntity d WHERE d.groupId = :groupId")
    fun findLatestTransactionId(groupId: Int): Long

    fun findByGroupIdAndTransactionId(
        groupId: Int,
        transactionId: Long
    ): List<DebtOperationEntity>

    fun deleteByTransactionIdAndGroupId(transactionId: Long, groupId: Int)
}
