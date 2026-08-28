package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId

fun interface GroupCodeChangedPort {
    fun onGroupCodeChanged(groupId: GroupId, refreshSplitter: Boolean)
}

object NoOpGroupCodeChangedPort : GroupCodeChangedPort {
    override fun onGroupCodeChanged(groupId: GroupId, refreshSplitter: Boolean) = Unit
}
