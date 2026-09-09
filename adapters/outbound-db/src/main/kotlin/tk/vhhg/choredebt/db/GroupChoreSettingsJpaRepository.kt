package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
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
}
