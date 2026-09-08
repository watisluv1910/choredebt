package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId

/**
 * Persistence port for group join codes (passwords).
 *
 * Application services use this contract to look up a group by code, rotate
 * codes, and avoid collisions; adapters implement it against storage.
 * Codes are stored as plaintext.
 *
 */
interface GroupPasswordRepository {
    /**
     * Find the group that currently uses `password` as its join code.
     *
     * @param password plaintext group code to look up.
     *
     * @return matching [GroupId], or `null` if none.
     */
    fun findByPassword(password: String): GroupId?

    /**
     * Load the current plaintext join code for a group.
     *
     * @param groupId group whose code is requested.
     *
     * @return plaintext code, or `null` if the row is missing.
     */
    fun findByGroupId(groupId: GroupId): String?

    /**
     * Locked read of the current plaintext group code, for rotation.
     *
     * @param groupId group whose code is locked.
     *
     * @return current plaintext code, or `null` if the row is missing.
     */
    fun findByGroupIdForUpdate(groupId: GroupId): String?

    /**
     * Insert the first join-code row for a group.
     *
     * @param groupId  group that receives the code.
     * @param password plaintext code to store.
     */
    fun insert(groupId: GroupId, password: String)

    /**
     * Replace the join code for a group that already has a row.
     *
     * @param groupId     group whose code is updated.
     * @param newPassword new plaintext code.
     */
    fun updatePassword(groupId: GroupId, newPassword: String)

    /**
     * All currently stored plaintext group codes.
     *
     * Used when generating a new code so it does not collide with an existing one.
     *
     * @return set of all group passwords.
     */
    fun allPasswords(): Set<String>
}
