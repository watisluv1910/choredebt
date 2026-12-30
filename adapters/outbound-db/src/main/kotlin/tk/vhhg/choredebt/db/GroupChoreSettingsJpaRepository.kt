package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import tk.vhhg.choredebt.db.entity.GroupChoreSettingsEntity

/**
 * Spring Data repository for [GroupChoreSettingsEntity]
 * (`group_chore_settings`).
 */
interface GroupChoreSettingsJpaRepository : JpaRepository<GroupChoreSettingsEntity, Int> {
    /**
     * Lock one settings row, skipping rows already locked by another session.
     *
     * @param groupId primary key.
     *
     * @return the locked row, or `null` if missing or skipped.
     */
    @Query(
        value = "SELECT * FROM group_chore_settings WHERE group_id = :groupId FOR UPDATE SKIP LOCKED",
        nativeQuery = true,
    )
    fun lockForUpdateSkipLocked(@Param("groupId") groupId: Int): GroupChoreSettingsEntity?

    /**
     * Insert a row with column defaults unless the group already has one.
     *
     * @param groupId primary key.
     *
     * @return number of rows inserted.
     */
    @Modifying
    @Query(
        value = "INSERT INTO group_chore_settings (group_id) VALUES (:groupId) ON CONFLICT DO NOTHING",
        nativeQuery = true,
    )
    fun insertIfMissing(@Param("groupId") groupId: Int): Int
}
