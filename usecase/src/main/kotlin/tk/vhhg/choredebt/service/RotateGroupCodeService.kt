package tk.vhhg.choredebt.service

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.GroupCodeGenerator
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupCodeChangedPort
import tk.vhhg.choredebt.port.GroupPasswordRepository
import tk.vhhg.choredebt.port.NoOpGroupCodeChangedPort

/**
 * Application service that replaces a group's join code with a newly generated unique password.
 */
@Service
class RotateGroupCodeService(
    private val groupPasswordRepo: GroupPasswordRepository,
    private val liveUpdates: GroupCodeChangedPort = NoOpGroupCodeChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Rotate the join code for `groupId` and notify live-update listeners.
     *
     * Locks the group's password row, generates a code that does not collide with any existing
     * password, and persists it. Listeners are notified via `notifyGroupCodeChanged`.
     *
     * @param groupId          group whose join code should change.
     * @param refreshSplitter  forwarded to [GroupCodeChangedPort.onGroupCodeChanged].
     *
     * @return the newly generated plaintext code.
     * @throws IllegalStateException if the group has no password row.
     */
    operator fun invoke(groupId: GroupId, refreshSplitter: Boolean): String {
        LogContext.setGroup(groupId)
        groupPasswordRepo.findByGroupIdForUpdate(groupId)
            ?: error("rotate called without group_passwords row for $groupId")
        val newCode = GroupCodeGenerator.generate(exclude = groupPasswordRepo.allPasswords())
        groupPasswordRepo.updatePassword(groupId, newCode)
        notifyGroupCodeChanged(liveUpdates, groupId, refreshSplitter)
        log.info(AppMarkers.AUTH) { "group code rotated group=${groupId.value} refreshSplitter=$refreshSplitter" }
        return newCode
    }
}
