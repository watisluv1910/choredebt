package tk.vhhg.choredebt.div

import org.springframework.stereotype.Component
import tk.vhhg.choredebt.div.sse.DebtsUpdate
import tk.vhhg.choredebt.div.sse.SseHub
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.service.GetGroupService

@Component
class DivLiveUpdateListener(
    private val getGroupService: GetGroupService,
    private val cardsFactory: DebtsCardFactory,
    private val sseHub: SseHub,
) : GroupDebtsChangedPort {

    override fun onGroupDebtsChanged(groupId: GroupId) {
        val members = getGroupService(groupId)
        val latest = cardsFactory.latestHistory(groupId)
        for (member in members) {
            sseHub.send(
                member.id,
                "debts.update",
                DebtsUpdate(
                    debtsCard = cardsFactory.debtsCard(member.id),
                    latestOperationId = latest?.first,
                    latestHistoryJson = latest?.second,
                ).toJson(),
            )
        }
    }
}
