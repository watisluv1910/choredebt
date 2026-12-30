package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId

/**
 * Outbound port notified after a group's members or invitation change.
 *
 * Application services invoke this (typically after a successful commit) so
 * adapters can push live updates to connected clients.
 *
 */
fun interface GroupMembersChangedPort {
    /**
     * Notify that members or the invitation of `groupId` have changed.
     *
     * @param groupId          group whose profile view should be refreshed.
     * @param refreshSplitter  `true` when somebody joined and clients should also
     *                         refresh the debt-splitter UI; `false` when only
     *                         the invitation changed.
     */
    fun onGroupMembersChanged(groupId: GroupId, refreshSplitter: Boolean)
}

/**
 * No-op [GroupMembersChangedPort] that ignores the notification.
 *
 * Used as the constructor default on invitation application services so
 * callers without a live-update adapter (for example unit tests) do not
 * publish events.
 *
 */
object NoOpGroupMembersChangedPort : GroupMembersChangedPort {
    override fun onGroupMembersChanged(groupId: GroupId, refreshSplitter: Boolean) = Unit
}
