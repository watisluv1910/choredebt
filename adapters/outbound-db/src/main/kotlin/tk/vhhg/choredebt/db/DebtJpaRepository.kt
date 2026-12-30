package tk.vhhg.choredebt.db

import org.springframework.data.domain.Limit
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.db.aggregate.BalanceAggregate
import tk.vhhg.choredebt.db.entity.DebtOperationEntity

/**
 * Spring Data repository for [DebtOperationEntity] (`debts`).
 */
@Repository
interface DebtJpaRepository : JpaRepository<DebtOperationEntity, Long> {

    /**
     * Operations in a group at or after a stored `created_at` value.
     *
     * @param groupId   owning group.
     * @param afterDate inclusive Unix-second lower bound.
     *
     * @return matching rows, oldest first.
     */
    fun findByGroupIdAndCreatedAtGreaterThanEqualOrderByIdAsc(
        groupId: Int,
        afterDate: Long
    ): List<DebtOperationEntity>

    /**
     * Distinct transaction ids for cursor pagination, newest first.
     *
     * When `cursor` is non-null, only `transactionId < cursor` is included.
     * Optional author, participant, and `created_at` bounds are applied
     * against the first operation of each transaction.
     *
     * @param groupId owning group.
     * @param cursor  exclusive upper bound, or `null` for the latest ids.
     * @param fromSeconds inclusive Unix-second lower bound on the first operation, or `null`.
     * @param toSeconds inclusive Unix-second upper bound on the first operation, or `null`.
     * @param authorId person who added the transaction, or `null`. Rows without
     * `createdBy` match by the lender on the first operation, except fines.
     * @param filterParticipants whether [participantIds] should be applied.
     * @param participantIds people who may appear on any operation; unused when
     * [filterParticipants] is false (pass a dummy id).
     * @param limit   maximum number of ids to return.
     *
     * @return grouped `operation_id` values ordered descending.
     */
    @Query(
        """
        SELECT d.transactionId FROM DebtOperationEntity d
        WHERE d.groupId = :groupId
        AND (:cursor IS NULL OR d.transactionId < :cursor)
        AND (:fromSeconds IS NULL OR (
          SELECT first.createdAt FROM DebtOperationEntity first
          WHERE first.groupId = d.groupId
            AND first.transactionId = d.transactionId
            AND first.id = (
              SELECT MIN(x.id) FROM DebtOperationEntity x
              WHERE x.groupId = d.groupId AND x.transactionId = d.transactionId
            )
        ) >= :fromSeconds)
        AND (:toSeconds IS NULL OR (
          SELECT first.createdAt FROM DebtOperationEntity first
          WHERE first.groupId = d.groupId
            AND first.transactionId = d.transactionId
            AND first.id = (
              SELECT MIN(x.id) FROM DebtOperationEntity x
              WHERE x.groupId = d.groupId AND x.transactionId = d.transactionId
            )
        ) <= :toSeconds)
        AND (:authorId IS NULL OR EXISTS (
          SELECT 1 FROM DebtOperationEntity first
          WHERE first.groupId = d.groupId
            AND first.transactionId = d.transactionId
            AND first.id = (
              SELECT MIN(x.id) FROM DebtOperationEntity x
              WHERE x.groupId = d.groupId AND x.transactionId = d.transactionId
            )
            AND (
              first.createdBy = :authorId
              OR (first.createdBy IS NULL AND first.operationType <> 'chore' AND (
                (first.amount >= 0 AND first.person1.id = :authorId)
                OR (first.amount < 0 AND first.person2.id = :authorId)
              ))
            )
        ))
        AND (:filterParticipants = FALSE OR EXISTS (
          SELECT 1 FROM DebtOperationEntity p
          WHERE p.groupId = d.groupId
            AND p.transactionId = d.transactionId
            AND (p.person1.id IN :participantIds OR p.person2.id IN :participantIds)
        ))
        GROUP BY d.transactionId
        ORDER BY d.transactionId DESC
    """
    )
    fun findTransactionIdsForHistory(
        groupId: Int,
        cursor: Long?,
        fromSeconds: Long?,
        toSeconds: Long?,
        authorId: Int?,
        filterParticipants: Boolean,
        participantIds: Collection<Int>,
        limit: Limit,
    ): List<Long>

    /**
     * All operations whose transaction id is in `transactionIds`.
     *
     * `person1` and `person2` are fetched in the same query.
     *
     * @param groupId        owning group.
     * @param transactionIds `operation_id` values to load.
     *
     * @return rows ordered by transaction id then row id, both descending.
     */
    @Query(
        """
        SELECT d FROM DebtOperationEntity d
        JOIN FETCH d.person1
        JOIN FETCH d.person2
        WHERE d.groupId = :groupId AND d.transactionId IN :transactionIds
        ORDER BY d.transactionId DESC, d.id DESC
        """
    )
    fun findByGroupIdAndTransactionIdIn(
        groupId: Int,
        transactionIds: Collection<Long>,
    ): List<DebtOperationEntity>

    /**
     * Net signed cents per ordered person pair in the group.
     *
     * @param groupId group whose `amount` values are summed.
     *
     * @return one [BalanceAggregate] per (`person1`, `person2`) pair.
     */
    @Query(
        """
        SELECT d.person1.id as person1, d.person2.id as person2, SUM(d.amount) as amount
        FROM DebtOperationEntity d WHERE d.groupId = :groupId
        GROUP BY d.person1.id, d.person2.id ORDER BY d.person1.id, d.person2.id ASC
        """
    )
    fun findGroupBalance(groupId: Int): List<BalanceAggregate>

    /**
     * Highest `operation_id` in the group.
     *
     * @param groupId group to inspect.
     *
     * @return max transaction id, or `0` when there are no rows.
     */
    @Query("SELECT COALESCE(MAX(d.transactionId), 0) FROM DebtOperationEntity d WHERE d.groupId = :groupId")
    fun findLatestTransactionId(groupId: Int): Long

    /**
     * Highest `operation_id` in the group that is not a fine.
     *
     * @param groupId group to inspect.
     *
     * @return max transaction id, or `0` when there are no such rows.
     */
    @Query(
        """
        SELECT COALESCE(MAX(d.transactionId), 0) FROM DebtOperationEntity d
        WHERE d.groupId = :groupId AND d.operationType <> 'chore'
        """
    )
    fun findLatestManualTransactionId(groupId: Int): Long

    /**
     * All operations that share one transaction id.
     *
     * @param groupId       owning group.
     * @param transactionId `operation_id`.
     *
     * @return matching rows ordered by row id, possibly empty.
     */
    fun findByGroupIdAndTransactionIdOrderByIdAsc(
        groupId: Int,
        transactionId: Long
    ): List<DebtOperationEntity>

    /**
     * Delete every row in the group with the given transaction id.
     *
     * @param transactionId `operation_id` to remove.
     * @param groupId       owning group.
     */
    fun deleteByTransactionIdAndGroupId(transactionId: Long, groupId: Int)
}
