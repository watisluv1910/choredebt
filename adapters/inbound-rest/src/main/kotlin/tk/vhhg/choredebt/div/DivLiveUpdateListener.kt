package tk.vhhg.choredebt.div

import org.springframework.stereotype.Component
import tk.vhhg.choredebt.div.sse.DebtsUpdate
import tk.vhhg.choredebt.div.sse.ProfileUpdate
import tk.vhhg.choredebt.div.sse.SseHub
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupCodeChangedPort
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.service.GetGroupService

@Component
class DivLiveUpdateListener(
    private val getGroupService: GetGroupService,
    private val cardsFactory: DebtsCardFactory,
    private val sseHub: SseHub,
) : GroupDebtsChangedPort, GroupCodeChangedPort {

    override fun onGroupDebtsChanged(groupId: GroupId) {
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

    override fun onGroupCodeChanged(groupId: GroupId, refreshSplitter: Boolean) {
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
