package tk.vhhg.choredebt.service

import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupChoresChangedPort
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.port.GroupMembersChangedPort

/**
 * Invoke [GroupDebtsChangedPort.onGroupDebtsChanged] only after a successful commit.
 *
 * When Spring transaction synchronization is active, the listener is registered with
 * [TransactionSynchronizationManager] and runs in `afterCommit`.
 * Unit tests that construct services without a transaction have no synchronization
 * active, so the port is invoked immediately.
 *
 * @param port    live-update listener to notify.
 * @param groupId group whose debt views should refresh.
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

/**
 * Invoke [GroupChoresChangedPort.onGroupChoresChanged] only after a successful commit.
 *
 * When Spring transaction synchronization is active, the listener is registered with
 * [TransactionSynchronizationManager] and runs in `afterCommit`.
 * Unit tests that construct services without a transaction have no synchronization
 * active, so the port is invoked immediately.
 *
 * @param port    live-update listener to notify.
 * @param groupId group whose chore views should refresh.
 */
internal fun notifyGroupChoresChanged(port: GroupChoresChangedPort, groupId: GroupId) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
        TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
            override fun afterCommit() {
                port.onGroupChoresChanged(groupId)
            }
        })
    } else {
        port.onGroupChoresChanged(groupId)
    }
}

/**
 * Invoke [GroupMembersChangedPort.onGroupMembersChanged] only after a successful commit.
 *
 * When Spring transaction synchronization is active, the listener is registered with
 * [TransactionSynchronizationManager] and runs in `afterCommit`.
 * Unit tests that construct services without a transaction have no synchronization
 * active, so the port is invoked immediately.
 *
 * @param port             live-update listener to notify.
 * @param groupId          group whose members or invitation changed.
 * @param refreshSplitter  whether clients should also refresh the split-debt widget.
 */
internal fun notifyGroupMembersChanged(
    port: GroupMembersChangedPort,
    groupId: GroupId,
    refreshSplitter: Boolean,
) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
        TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
            override fun afterCommit() {
                port.onGroupMembersChanged(groupId, refreshSplitter)
            }
        })
    } else {
        port.onGroupMembersChanged(groupId, refreshSplitter)
    }
}
