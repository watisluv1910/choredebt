package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import tk.vhhg.choredebt.db.entity.ChoreResponsibilityEntity
import tk.vhhg.choredebt.db.entity.ChoreResponsibilityId

/**
 * Spring Data repository for [ChoreResponsibilityEntity]
 * (`chore_responsibilities`).
 */
interface ChoreResponsibilityJpaRepository : JpaRepository<ChoreResponsibilityEntity, ChoreResponsibilityId> {
    /**
     * Assignments for one chore.
     *
     * @param choreId first component of [ChoreResponsibilityId].
     *
     * @return all rows for that chore.
     */
    fun findByIdChoreId(choreId: Long): List<ChoreResponsibilityEntity>

    /**
     * Delete every assignment for a chore.
     *
     * @param choreId chore whose rows are removed.
     */
    fun deleteByIdChoreId(choreId: Long)

    /**
     * Assignments for one person across all chores.
     *
     * @param personId second component of [ChoreResponsibilityId].
     *
     * @return all rows for that person.
     */
    fun findByIdPersonId(personId: Int): List<ChoreResponsibilityEntity>
}
