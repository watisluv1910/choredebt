package tk.vhhg.choredebt.service

import org.springframework.stereotype.Service
import tk.vhhg.choredebt.model.GroupCodeGenerator
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupCodeChangedPort
import tk.vhhg.choredebt.port.GroupPasswordRepository
import tk.vhhg.choredebt.port.NoOpGroupCodeChangedPort

@Service
class RotateGroupCodeService(
    private val groupPasswordRepo: GroupPasswordRepository,
    private val liveUpdates: GroupCodeChangedPort = NoOpGroupCodeChangedPort,
) {
    operator fun invoke(groupId: GroupId, refreshSplitter: Boolean): String {
        groupPasswordRepo.findByGroupIdForUpdate(groupId)
            ?: error("rotate called without group_passwords row for $groupId")
        val newCode = GroupCodeGenerator.generate(exclude = groupPasswordRepo.allPasswords())
        groupPasswordRepo.updatePassword(groupId, newCode)
        notifyGroupCodeChanged(liveUpdates, groupId, refreshSplitter)
        return newCode
    }
}
