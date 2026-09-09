package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupChoreSettings
import tk.vhhg.choredebt.model.GroupId

/**
 * Persistence port for per-group chore settings.
 *
 * Application services use this contract to load and save
 * [GroupChoreSettings] (timezone, reminder hour, Telegram chat, penalties);
 * adapters implement it against storage.
 *
 */
interface GroupChoreSettingsRepository {
    /**
     * Load settings for a group if a row exists.
     *
     * @param groupId group whose settings are requested.
     *
     * @return stored settings, or `null` if none have been created.
     */
    fun find(groupId: GroupId): GroupChoreSettings?

    /**
     * Load settings for a group, creating a default row if missing.
     *
     * @param groupId group whose settings are requested.
     *
     * @return existing or newly created [GroupChoreSettings].
     */
    fun getOrCreate(groupId: GroupId): GroupChoreSettings

    /**
     * Persist settings for a group.
     *
     * @param settings settings to store.
     *
     * @return stored settings.
     */
    fun save(settings: GroupChoreSettings): GroupChoreSettings

    /**
     * List settings for every group that has a row.
     *
     * Used by the daily chore job to iterate groups.
     *
     * @return all stored [GroupChoreSettings].
     */
    fun listAll(): List<GroupChoreSettings>

    /**
     * Group ids that have a settings row, for the daily job loop.
     *
     * @return every `group_id` in `group_chore_settings`.
     */
    fun listGroupIds(): List<GroupId> = listAll().map { it.groupId }

    /**
     * Lock one settings row with `FOR UPDATE SKIP LOCKED`.
     *
     * @param groupId group whose row to lock.
     *
     * @return locked settings, or `null` if missing or already locked by another session.
     */
    fun lockForUpdateSkipLocked(groupId: GroupId): GroupChoreSettings? = find(groupId)
}
