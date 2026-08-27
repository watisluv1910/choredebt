package tk.vhhg.choredebt.div

import divkit.dsl.data
import divkit.dsl.divan
import divkit.dsl.scope.DivScope
import org.springframework.stereotype.Component
import tk.vhhg.choredebt.div.page.BottomNavBar
import tk.vhhg.choredebt.div.page.DebtsCard
import tk.vhhg.choredebt.div.page.HistoryRow
import tk.vhhg.choredebt.div.page.NavItem
import tk.vhhg.choredebt.div.page.NoHistoryRow
import tk.vhhg.choredebt.div.page.ProfilePage
import tk.vhhg.choredebt.div.page.SplitterWidget
import tk.vhhg.choredebt.div.sse.SseSnapshot
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.GetGroupPasswordService
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.GetThemesService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.debt.GetHistoryService
import tools.jackson.databind.json.JsonMapper

@Component
class DebtsCardFactory(
    private val getBalanceService: GetBalanceService,
    private val getGroupService: GetGroupService,
    private val getHistoryService: GetHistoryService,
    private val getGroupPasswordService: GetGroupPasswordService,
    private val getThemesService: GetThemesService,
) {

    fun debtsCard(userId: PersonId): String {
        val balances = getBalanceService(userId)
        return card { DebtsCard(userId, balances) }.json
    }

    fun splitterWidget(userId: PersonId): String {
        val members = getGroupService(userId)
        return card { SplitterWidget(userId, members) }.json
    }

    fun navCard(): String = card {
        BottomNavBar(
            items = listOf(
                NavItem(id = "profile", label = "divkit-asset://profile.svg"),
                NavItem(id = "debts", label = "divkit-asset://finance.svg"),
                NavItem(id = "history", label = "divkit-asset://history.svg"),
            )
        )
    }.json

    fun profileCard(userId: PersonId, username: String): String = card {
        ProfilePage(
            username = username,
            groupPassword = getGroupPasswordService(userId),
            themes = getThemesService(),
        )
    }.json

    fun snapshot(userId: PersonId, username: String): SseSnapshot {
        val members = getGroupService(userId)
        val latest = members.firstOrNull()?.groupId?.let { latestHistory(it) }
        return SseSnapshot(
            cards = mapOf(
                "debtsCard" to debtsCard(userId),
                "splitterWidget" to splitterWidget(userId),
                "nav" to navCard(),
                "profileCard" to profileCard(userId, username),
            ),
            latestOperationId = latest?.first,
            latestHistoryJson = latest?.second,
        )
    }

    fun historyRow(op: DebtOperation): String = historyCard(op).json
    fun noHistoryRow(): String = noHistoryCard().json

    fun latestHistory(groupId: GroupId): Pair<Long, String>? {
        val op = getHistoryService(groupId, cursor = null, limit = 1).items.firstOrNull()
        return if (op == null) {
            -1L to noHistoryRow()
        } else {
            op.id to historyRow(op)
        }
    }

    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)

    private fun card(div: DivScope.() -> divkit.dsl.Div) = divan {
        data(logId = "scaffold", div = div())
    }

    private fun historyCard(op: DebtOperation) = divan {
        data(logId = "historyRow", div = HistoryRow(op))
    }

    private fun noHistoryCard() = divan {
        data(logId = "historyRow", div = NoHistoryRow())
    }
}
