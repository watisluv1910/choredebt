package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId

/**
 * Outbound port notified after a group's debts change.
 *
 * Application services invoke this (typically after a successful commit) so
 * adapters can push live updates to connected clients.
 *
 */
fun interface GroupDebtsChangedPort {
    /**
     * Notify that debts for `groupId` have changed.
     *
     * @param groupId group whose debt state should be refreshed.
     */
    fun onGroupDebtsChanged(groupId: GroupId)
}

/**
 * No-op [GroupDebtsChangedPort] that ignores the notification.
 *
 * Used as the constructor default on debt and chore-penalty application
 * services so callers without a live-update adapter (for example unit tests)
 * do not publish events.
 *
 */
object NoOpGroupDebtsChangedPort : GroupDebtsChangedPort {
    override fun onGroupDebtsChanged(groupId: GroupId) {}
}
