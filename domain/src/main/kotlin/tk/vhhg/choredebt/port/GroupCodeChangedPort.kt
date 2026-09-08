package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId

/**
 * Outbound port notified after a group's join code (password) changes.
 *
 * Application services invoke this (typically after a successful commit) so
 * adapters can push live updates to connected clients.
 *
 */
fun interface GroupCodeChangedPort {
    /**
     * Notify that the join code for `groupId` has changed.
     *
     * @param groupId          group whose code should be refreshed.
     * @param refreshSplitter  `true` when clients should also refresh the
     *                         debt-splitter UI; `false` when only the
     *                         profile/code display needs updating.
     */
    fun onGroupCodeChanged(groupId: GroupId, refreshSplitter: Boolean)
}

/**
 * No-op [GroupCodeChangedPort] that ignores the notification.
 *
 * Used as the constructor default on code-rotation application services so
 * callers without a live-update adapter (for example unit tests) do not
 * publish events.
 *
 */
object NoOpGroupCodeChangedPort : GroupCodeChangedPort {
    override fun onGroupCodeChanged(groupId: GroupId, refreshSplitter: Boolean) = Unit
}
