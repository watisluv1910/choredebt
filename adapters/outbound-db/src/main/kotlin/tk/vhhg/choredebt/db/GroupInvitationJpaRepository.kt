package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import tk.vhhg.choredebt.db.entity.GroupInvitationEntity

/**
 * Spring Data repository for [GroupInvitationEntity] (`group_invitations`).
 */
interface GroupInvitationJpaRepository : JpaRepository<GroupInvitationEntity, Int> {
    /**
     * Row whose link token matches.
     *
     * @param token `group_invitations.token`.
     *
     * @return matching row, or `null`.
     */
    fun findByToken(token: String): GroupInvitationEntity?

    /**
     * Insert the group's row or overwrite it.
     *
     * @param groupId   primary key.
     * @param token     new link token.
     * @param createdBy inviting person.
     * @param expiresAt Unix seconds.
     *
     * @return number of rows written.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        value = """
            INSERT INTO group_invitations (group_id, token, created_by, expires_at)
            VALUES (:groupId, :token, :createdBy, :expiresAt)
            ON CONFLICT (group_id) DO UPDATE
            SET token = excluded.token, created_by = excluded.created_by, expires_at = excluded.expires_at
            """,
        nativeQuery = true,
    )
    fun replace(
        @Param("groupId") groupId: Int,
        @Param("token") token: String,
        @Param("createdBy") createdBy: Int,
        @Param("expiresAt") expiresAt: Long,
    ): Int

    /**
     * Insert the group's row, or overwrite it only when it has expired.
     *
     * @param groupId   primary key.
     * @param token     new link token.
     * @param createdBy inviting person.
     * @param expiresAt Unix seconds.
     * @param now       Unix seconds compared to the stored `expires_at`.
     *
     * @return number of rows written.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        value = """
            INSERT INTO group_invitations (group_id, token, created_by, expires_at)
            VALUES (:groupId, :token, :createdBy, :expiresAt)
            ON CONFLICT (group_id) DO UPDATE
            SET token = excluded.token, created_by = excluded.created_by, expires_at = excluded.expires_at
            WHERE group_invitations.expires_at <= :now
            """,
        nativeQuery = true,
    )
    fun replaceExpired(
        @Param("groupId") groupId: Int,
        @Param("token") token: String,
        @Param("createdBy") createdBy: Int,
        @Param("expiresAt") expiresAt: Long,
        @Param("now") now: Long,
    ): Int

    /**
     * Delete the group's row, if any.
     *
     * @param groupId primary key.
     */
    fun deleteByGroupId(groupId: Int)
}
