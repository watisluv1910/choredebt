package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import tk.vhhg.choredebt.db.entity.PersonEntity

interface PersonJpaRepository : JpaRepository<PersonEntity, Int> {
    @Query("SELECT p FROM PersonEntity p WHERE p.groupId = :groupId ORDER BY p.id ASC")
    fun findByGroupIdOrderByIdAsc(groupId: Int): List<PersonEntity>

    fun findByUsername(username: String): PersonEntity?
}
