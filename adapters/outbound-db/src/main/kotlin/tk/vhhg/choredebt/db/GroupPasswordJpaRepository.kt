package tk.vhhg.choredebt.db

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import tk.vhhg.choredebt.db.entity.GroupPasswordEntity
import tk.vhhg.choredebt.model.GroupId

/**
 * Spring Data repository for [GroupPasswordEntity] (`group_passwords`).
 */
interface GroupPasswordJpaRepository : JpaRepository<GroupPasswordEntity, Int> {
    /**
     * Row whose plaintext join code matches.
     *
     * @param password `group_passwords.password`.
     *
     * @return matching row, or `null`.
     */
    fun findByPassword(password: String): GroupPasswordEntity?

    /**
     * Next unused group id from `group_id_seq`.
     *
     * @return the next sequence value.
     */
    @Query(value = "SELECT nextval('group_id_seq')", nativeQuery = true)
    fun findNextId(): Long

    /**
     * Join-code row for a group.
     *
     * @param groupId group whose password is loaded.
     *
     * @return matching row, or `null`.
     */
    fun findByGroupId(groupId: GroupId): GroupPasswordEntity?

    /**
     * Join-code row locked with [LockModeType.PESSIMISTIC_WRITE].
     *
     * @param groupId `group_passwords.group_id`.
     *
     * @return locked row, or `null` if missing.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM GroupPasswordEntity g WHERE g.groupId = :groupId")
    fun findByGroupIdForUpdate(@Param("groupId") groupId: Int): GroupPasswordEntity?

    /**
     * Replace the plaintext join code for a group.
     *
     * @param groupId  `group_passwords.group_id`.
     * @param password new plaintext code.
     *
     * @return number of rows updated.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE GroupPasswordEntity g SET g.password = :password WHERE g.groupId = :groupId")
    fun updatePassword(@Param("groupId") groupId: Int, @Param("password") password: String): Int
}
