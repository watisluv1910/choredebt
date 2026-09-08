package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId

/**
 * Outbound port notified after a group's chore catalog or open assignments change.
 *
 * Application services invoke this (typically after a successful commit) so
 * adapters can push live updates to connected clients.
 *
 */
fun interface GroupChoresChangedPort {
    /**
     * Notify that chores for `groupId` have changed.
     *
     * @param groupId group whose chore state should be refreshed.
     */
    fun onGroupChoresChanged(groupId: GroupId)
}

/**
 * No-op [GroupChoresChangedPort] that ignores the notification.
 *
 * Used as the constructor default on chore application services so callers
 * without a live-update adapter (for example unit tests) do not publish events.
 *
 */
object NoOpGroupChoresChangedPort : GroupChoresChangedPort {
    override fun onGroupChoresChanged(groupId: GroupId) = Unit
}
