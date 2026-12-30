package tk.vhhg.choredebt.div

import org.springframework.stereotype.Component
import tk.vhhg.choredebt.div.sse.DebtsUpdate
import tk.vhhg.choredebt.div.sse.ProfileUpdate
import tk.vhhg.choredebt.div.sse.SseHub
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.service.GetGroupService

/**
 * Pushes DivKit live updates when group debts, members, or the invitation change.
 *
 * Not a [tk.vhhg.choredebt.port.GroupDebtsChangedPort] bean: web applies
 * updates only after Postgres LISTEN so worker mutations still reach SSE
 * without an in-process double push.
 *
 * SSE event names:
 *
 * - `debts.update` — [tk.vhhg.choredebt.div.sse.DebtsUpdate]
 * - `profile.update` — [tk.vhhg.choredebt.div.sse.ProfileUpdate]
 *
 * @param getGroupService members who should receive the event
 * @param cardsFactory rebuilt card JSON
 * @param sseHub delivery to `GET /div/sse` emitters
 */
@Component
class DivLiveUpdateListener(
    private val getGroupService: GetGroupService,
    private val cardsFactory: DebtsCardFactory,
    private val sseHub: SseHub,
) {

    /**
     * Rebuilds each member's debts card and latest history, then sends `debts.update`.
     *
     * @param groupId group whose balances changed
     */
    fun onGroupDebtsChanged(groupId: GroupId) {
        val members = getGroupService(groupId)
        for (member in members) {
            val debtsCard = cardsFactory.debtsCard(member.id)
            sseHub.send(member.id, "debts.update") { zone ->
                val latest = cardsFactory.latestHistory(groupId, zone)
                DebtsUpdate(
                    debtsCard = debtsCard,
                    latestTransactionId = latest?.first,
                    latestHistoryJson = latest?.second,
                ).toJson()
            }
        }
    }

    /**
     * Sends `profile.update` with a new profile card.
     *
     * When `refreshSplitter` is `true`, the payload also includes a rebuilt
     * splitter widget (new member joined).
     *
     * @param groupId group whose members or invitation changed
     * @param refreshSplitter whether to include `splitterWidget` in the payload
     */
    fun onGroupMembersChanged(groupId: GroupId, refreshSplitter: Boolean) {
        for (member in getGroupService(groupId)) {
            sseHub.send(
                member.id,
                "profile.update",
                ProfileUpdate(
                    profileCard = cardsFactory.profileCard(member.id, member.username),
                    splitterWidget = if (refreshSplitter) {
                        cardsFactory.splitterWidget(member.id)
                    } else {
                        null
                    },
                ).toJson(),
            )
        }
    }
}
