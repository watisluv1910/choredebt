package tk.vhhg.choredebt.service

import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupCodeChangedPort
import kotlin.test.Test
import kotlin.test.assertEquals

class GroupCodeChangedNotifyTest {

    @Test
    fun notifyGroupCodeChangedInvokesImmediatelyWithoutActiveTransaction() {
        val port = RecordingGroupCodeChangedPort()
        notifyGroupCodeChanged(port, GroupId(1), refreshSplitter = true)
        assertEquals(listOf(RecordingGroupCodeChangedPort.Call(GroupId(1), true)), port.calls)
    }

    @Test
    fun notifyGroupCodeChangedDefersUntilAfterCommitWhenSynchronizationActive() {
        val port = RecordingGroupCodeChangedPort()
        TransactionSynchronizationManager.initSynchronization()
        try {
            notifyGroupCodeChanged(port, GroupId(2), refreshSplitter = false)
            assertEquals(emptyList(), port.calls)
            TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCommit() }
            assertEquals(listOf(RecordingGroupCodeChangedPort.Call(GroupId(2), false)), port.calls)
        } finally {
            TransactionSynchronizationManager.clear()
        }
    }

    @Test
    fun notifyGroupCodeChangedDoesNotRunOnRollback() {
        val port = RecordingGroupCodeChangedPort()
        TransactionSynchronizationManager.initSynchronization()
        try {
            notifyGroupCodeChanged(port, GroupId(3), refreshSplitter = true)
            TransactionSynchronizationManager.getSynchronizations().forEach {
                it.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK)
            }
            assertEquals(emptyList(), port.calls)
        } finally {
            TransactionSynchronizationManager.clear()
        }
    }
}

private class RecordingGroupCodeChangedPort : GroupCodeChangedPort {
    data class Call(val groupId: GroupId, val refreshSplitter: Boolean)

    val calls = mutableListOf<Call>()

    override fun onGroupCodeChanged(groupId: GroupId, refreshSplitter: Boolean) {
        calls += Call(groupId, refreshSplitter)
    }
}
