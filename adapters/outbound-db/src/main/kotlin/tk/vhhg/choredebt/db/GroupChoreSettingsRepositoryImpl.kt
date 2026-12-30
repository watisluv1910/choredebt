package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.toDomain
import tk.vhhg.choredebt.db.entity.toEntity
import tk.vhhg.choredebt.model.GroupChoreSettings
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupChoreSettingsRepository
import kotlin.jvm.optionals.getOrNull

/**
 * JPA implementation of [GroupChoreSettingsRepository].
 *
 * Maps [GroupChoreSettings] to the `group_chore_settings` table
 * (one row per group).
 *
 */
@Repository
class GroupChoreSettingsRepositoryImpl(
    private val jpa: GroupChoreSettingsJpaRepository,
) : GroupChoreSettingsRepository {
    /**
     * Load settings for a group.
     *
     * @param groupId primary key of the settings row.
     *
     * @return mapped settings, or `null` if no row exists.
     */
    override fun find(groupId: GroupId): GroupChoreSettings? =
        jpa.findById(groupId.value).getOrNull()?.toDomain()

    /**
     * Return existing settings, or insert a row with column defaults.
     *
     * Two replicas may ask for the same missing row at once; the loser reads
     * the winner's row.
     *
     * @param groupId group to load or create.
     *
     * @return persisted [GroupChoreSettings].
     */
    @Transactional
    override fun getOrCreate(groupId: GroupId): GroupChoreSettings {
        find(groupId)?.let { return it }
        jpa.insertIfMissing(groupId.value)
        return find(groupId) ?: error("group_chore_settings row missing for $groupId")
    }

    /**
     * Persist a settings snapshot.
     *
     * @param settings domain settings to write.
     *
     * @return mapped row after save.
     */
    override fun save(settings: GroupChoreSettings): GroupChoreSettings =
        jpa.save(settings.toEntity()).toDomain()

    /**
     * All group chore settings rows.
     *
     * @return every mapped [GroupChoreSettings].
     */
    override fun listAll(): List<GroupChoreSettings> = jpa.findAll().map { it.toDomain() }

    /**
     * Group ids that have a settings row.
     *
     * @return every `group_id` in `group_chore_settings`.
     */
    override fun listGroupIds(): List<GroupId> =
        jpa.findAll().map { GroupId(it.groupId) }

    /**
     * Lock one settings row with `FOR UPDATE SKIP LOCKED`.
     *
     * @param groupId group whose row to lock.
     *
     * @return locked settings, or `null` if missing or already locked.
     */
    override fun lockForUpdateSkipLocked(groupId: GroupId): GroupChoreSettings? =
        jpa.lockForUpdateSkipLocked(groupId.value)?.toDomain()
}
