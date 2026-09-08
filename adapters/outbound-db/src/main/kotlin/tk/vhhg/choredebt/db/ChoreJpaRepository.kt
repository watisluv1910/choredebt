package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import tk.vhhg.choredebt.db.entity.ChoreEntity
import jakarta.persistence.LockModeType

/**
 * Spring Data repository for [ChoreEntity] (`chores`).
 */
interface ChoreJpaRepository : JpaRepository<ChoreEntity, Long> {
    /**
     * Chore with a stable code inside a group.
     *
     * @param groupId owning group.
     * @param code    unique `chores.code`.
     *
     * @return matching row, or `null`.
     */
    fun findByGroupIdAndCode(groupId: Int, code: String): ChoreEntity?

    /**
     * All chores in a group, including archived, ordered by name.
     *
     * @param groupId owning group.
     *
     * @return rows ordered by `name` ascending.
     */
    fun findByGroupIdOrderByNameAsc(groupId: Int): List<ChoreEntity>

    /**
     * Non-archived chores in a group, ordered by name.
     *
     * @param groupId owning group.
     *
     * @return rows with `archived = false`, ordered by `name` ascending.
     */
    fun findByGroupIdAndArchivedFalseOrderByNameAsc(groupId: Int): List<ChoreEntity>

    /**
     * Load a chore under [LockModeType.PESSIMISTIC_WRITE].
     *
     * @param id primary key.
     *
     * @return locked row, or `null` if missing.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ChoreEntity c WHERE c.id = :id")
    fun lockById(id: Long): ChoreEntity?
}
