package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId

interface GroupPasswordRepository {
    fun findByPassword(password: String): GroupId?

    fun findByGroupId(groupId: GroupId): String?

    /** Locked read for rotate; returns current plaintext or null if row missing. */
    fun findByGroupIdForUpdate(groupId: GroupId): String?

    fun insert(groupId: GroupId, password: String)

    fun updatePassword(groupId: GroupId, newPassword: String)

    fun allPasswords(): Set<String>
}
