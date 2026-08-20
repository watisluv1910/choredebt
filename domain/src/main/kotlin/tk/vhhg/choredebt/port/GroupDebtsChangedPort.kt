package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId

fun interface GroupDebtsChangedPort {
    fun onGroupDebtsChanged(groupId: GroupId)
}

object NoOpGroupDebtsChangedPort : GroupDebtsChangedPort {
    override fun onGroupDebtsChanged(groupId: GroupId) {}
}
