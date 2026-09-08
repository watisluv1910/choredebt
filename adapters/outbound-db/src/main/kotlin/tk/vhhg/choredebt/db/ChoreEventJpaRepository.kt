package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import tk.vhhg.choredebt.db.entity.ChoreEventEntity

/**
 * Spring Data repository for [ChoreEventEntity] (`chore_events`).
 */
interface ChoreEventJpaRepository : JpaRepository<ChoreEventEntity, Long> {
    /**
     * Incomplete event for a chore, if any.
     *
     * @param choreId chore that may have at most one open event.
     *
     * @return row with `completedAt` null, or `null`.
     */
    fun findByChoreIdAndCompletedAtIsNull(choreId: Long): ChoreEventEntity?

    /**
     * Incomplete events in a group, ordered by id.
     *
     * @param groupId owning group.
     *
     * @return open events ordered by `id` ascending.
     */
    fun findByGroupIdAndCompletedAtIsNullOrderByIdAsc(groupId: Int): List<ChoreEventEntity>

    /**
     * Every event for a chore.
     *
     * @param choreId chore whose history is loaded.
     *
     * @return all matching rows.
     */
    fun findByChoreId(choreId: Long): List<ChoreEventEntity>

    /**
     * Completed events attributed to one person on one chore.
     *
     * @param choreId     chore to count.
     * @param completedBy `completed_by` person id.
     *
     * @return number of rows with a non-null `completedAt`.
     */
    fun countByChoreIdAndCompletedByAndCompletedAtIsNotNull(choreId: Long, completedBy: Int): Long

    /**
     * Completion counts grouped by chore and completing person.
     *
     * @param groupId group whose completed events are aggregated.
     *
     * @return one [CompletionCountRow] per (`choreId`, `personId`) pair.
     */
    @Query(
        """
        SELECT e.choreId AS choreId, e.completedBy AS personId, COUNT(e) AS doneCount
        FROM ChoreEventEntity e
        WHERE e.groupId = :groupId AND e.completedAt IS NOT NULL AND e.completedBy IS NOT NULL
        GROUP BY e.choreId, e.completedBy
        """
    )
    fun completionCounts(groupId: Int): List<CompletionCountRow>
}

/**
 * Projection used by [ChoreEventJpaRepository.completionCounts].
 */
interface CompletionCountRow {
    /** Chore primary key. */
    val choreId: Long
    /** `completed_by` person id. */
    val personId: Int
    /** Number of completed events for that pair. */
    val doneCount: Long
}
