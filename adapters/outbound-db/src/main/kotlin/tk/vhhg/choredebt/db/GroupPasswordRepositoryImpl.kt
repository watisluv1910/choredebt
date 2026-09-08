package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.GroupPasswordEntity
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupPasswordRepository

/**
 * JPA implementation of [GroupPasswordRepository].
 *
 * Stores plaintext group join codes on `group_passwords`.
 *
 */
@Repository
class GroupPasswordRepositoryImpl(
    private val groupPasswordJpaRepository: GroupPasswordJpaRepository,
) : GroupPasswordRepository {

    /**
     * Resolve a group from a join code.
     *
     * @param password plaintext code on `group_passwords.password`.
     *
     * @return matching [GroupId], or `null`.
     */
    override fun findByPassword(password: String): GroupId? =
        groupPasswordJpaRepository.findByPassword(password)?.groupId?.let(::GroupId)

    /**
     * Current join code for a group.
     *
     * @param groupId group whose password row is read.
     *
     * @return plaintext password, or `null` if missing.
     */
    override fun findByGroupId(groupId: GroupId): String? =
        groupPasswordJpaRepository.findByGroupId(groupId)?.password

    /**
     * Join code under a pessimistic write lock, for rotation.
     *
     * @param groupId group whose row is locked.
     *
     * @return plaintext password, or `null` if missing.
     */
    override fun findByGroupIdForUpdate(groupId: GroupId): String? =
        groupPasswordJpaRepository.findByGroupIdForUpdate(groupId.value)?.password

    /**
     * Insert a join-code row for a group.
     *
     * @param groupId  group the code belongs to.
     * @param password plaintext code to store.
     */
    override fun insert(groupId: GroupId, password: String) {
        groupPasswordJpaRepository.save(
            GroupPasswordEntity(
                groupId = groupId.value,
                password = password,
            )
        )
    }

    /**
     * Replace the join code for an existing group row.
     *
     * @param groupId     group to update.
     * @param newPassword replacement plaintext code.
     *
     * @throws IllegalStateException if no row was updated.
     */
    @Transactional
    override fun updatePassword(groupId: GroupId, newPassword: String) {
        val updated = groupPasswordJpaRepository.updatePassword(groupId.value, newPassword)
        check(updated == 1) { "group password row missing for group $groupId" }
    }

    /**
     * Every stored join code, used to avoid collisions when generating a new one.
     *
     * @return set of plaintext passwords.
     */
    override fun allPasswords(): Set<String> =
        groupPasswordJpaRepository.findAll().map { it.password }.toSet()
}
