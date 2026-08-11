package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import tk.vhhg.choredebt.db.entity.GroupPasswordEntity
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId

interface GroupPasswordJpaRepository : JpaRepository<GroupPasswordEntity, Int> {
    fun findByPassword(password: String): GroupPasswordEntity?

    @Query("SELECT COALESCE(MAX(p.groupId) + 1, 1) from PersonEntity p WHERE p.groupId IS NOT NULL")
    fun findNextId(): Int

    fun findByGroupId(groupId: GroupId): GroupPasswordEntity?

}