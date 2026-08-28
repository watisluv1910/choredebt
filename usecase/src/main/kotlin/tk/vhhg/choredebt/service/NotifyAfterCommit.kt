package tk.vhhg.choredebt.service

import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupCodeChangedPort
import tk.vhhg.choredebt.port.GroupDebtsChangedPort

/**
 * Invokes [GroupDebtsChangedPort] only after a successful commit.
 *
 * Production always runs inside `@Transactional`. Unit tests that construct services without a
 * Spring transaction have no synchronization active, so the port is invoked immediately.
 */
internal fun notifyGroupDebtsChanged(port: GroupDebtsChangedPort, groupId: GroupId) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
        TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
            override fun afterCommit() {
                port.onGroupDebtsChanged(groupId)
            }
        })
    } else {
        port.onGroupDebtsChanged(groupId)
    }
}

internal fun notifyGroupCodeChanged(
    port: GroupCodeChangedPort,
    groupId: GroupId,
    refreshSplitter: Boolean,
) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
        TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
            override fun afterCommit() {
                port.onGroupCodeChanged(groupId, refreshSplitter)
            }
        })
    } else {
        port.onGroupCodeChanged(groupId, refreshSplitter)
    }
}
