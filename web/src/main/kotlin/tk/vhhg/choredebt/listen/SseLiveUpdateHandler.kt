package tk.vhhg.choredebt.listen

import org.springframework.stereotype.Component
import tk.vhhg.choredebt.div.DivLiveUpdateListener
import tk.vhhg.choredebt.live.LiveUpdateMessage
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.web.WebLiveUpdateListener
import java.util.concurrent.atomic.AtomicInteger

/**
 * Applies a Postgres live-update payload to browser and DivKit SSE hubs.
 *
 * Web handles UI refresh only through this path, not as [tk.vhhg.choredebt.port.GroupDebtsChangedPort]
 * beans, so a NOTIFY is applied once.
 */
@Component
class SseLiveUpdateHandler(
    private val web: WebLiveUpdateListener,
    private val div: DivLiveUpdateListener,
) {
    internal val handleCount = AtomicInteger()

    fun handle(message: LiveUpdateMessage) {
        handleCount.incrementAndGet()
        when (message.kind) {
            LiveUpdateMessage.Kind.DEBTS -> refreshDebts(message.groupId)
            LiveUpdateMessage.Kind.CHORES -> web.onGroupChoresChanged(message.groupId)
            LiveUpdateMessage.Kind.MEMBERS -> {
                web.onGroupMembersChanged(message.groupId)
                div.onGroupMembersChanged(message.groupId, message.refreshSplitter)
                if (message.refreshSplitter) {
                    // Debts and chores show the same people and names.
                    refreshDebts(message.groupId)
                    web.onGroupChoresChanged(message.groupId)
                }
            }
        }
    }

    private fun refreshDebts(groupId: GroupId) {
        web.onGroupDebtsChanged(groupId)
        div.onGroupDebtsChanged(groupId)
    }
}
