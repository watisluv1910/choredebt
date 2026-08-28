package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.GroupPasswordEntity
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupPasswordRepository

@Repository
class GroupPasswordRepositoryImpl(
    private val groupPasswordJpaRepository: GroupPasswordJpaRepository,
) : GroupPasswordRepository {

    override fun findByPassword(password: String): GroupId? =
        groupPasswordJpaRepository.findByPassword(password)?.groupId?.let(::GroupId)

    override fun findByGroupId(groupId: GroupId): String? =
        groupPasswordJpaRepository.findByGroupId(groupId)?.password

    override fun findByGroupIdForUpdate(groupId: GroupId): String? =
        groupPasswordJpaRepository.findByGroupIdForUpdate(groupId.value)?.password

    override fun insert(groupId: GroupId, password: String) {
        groupPasswordJpaRepository.save(
            GroupPasswordEntity(
                groupId = groupId.value,
                password = password,
            )
        )
    }

    @Transactional
    override fun updatePassword(groupId: GroupId, newPassword: String) {
        val updated = groupPasswordJpaRepository.updatePassword(groupId.value, newPassword)
        check(updated == 1) { "group password row missing for group $groupId" }
    }

    override fun allPasswords(): Set<String> =
        groupPasswordJpaRepository.findAll().map { it.password }.toSet()
}
