package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import tk.vhhg.choredebt.db.entity.GroupChoreSettingsEntity

/**
 * Spring Data repository for [GroupChoreSettingsEntity]
 * (`group_chore_settings`).
 */
interface GroupChoreSettingsJpaRepository : JpaRepository<GroupChoreSettingsEntity, Int>
