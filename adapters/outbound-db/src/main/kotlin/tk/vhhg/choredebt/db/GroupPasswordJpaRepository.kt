package tk.vhhg.choredebt.db

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import tk.vhhg.choredebt.db.entity.GroupPasswordEntity
import tk.vhhg.choredebt.model.GroupId

interface GroupPasswordJpaRepository : JpaRepository<GroupPasswordEntity, Int> {
    fun findByPassword(password: String): GroupPasswordEntity?

    @Query("SELECT COALESCE(MAX(p.groupId) + 1, 1) from PersonEntity p WHERE p.groupId IS NOT NULL")
    fun findNextId(): Int

    fun findByGroupId(groupId: GroupId): GroupPasswordEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM GroupPasswordEntity g WHERE g.groupId = :groupId")
    fun findByGroupIdForUpdate(@Param("groupId") groupId: Int): GroupPasswordEntity?

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE GroupPasswordEntity g SET g.password = :password WHERE g.groupId = :groupId")
    fun updatePassword(@Param("groupId") groupId: Int, @Param("password") password: String): Int
}