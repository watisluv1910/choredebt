package tk.vhhg.choredebt.div

import divkit.dsl.data
import divkit.dsl.divan
import divkit.dsl.scope.DivScope
import org.springframework.stereotype.Component
import tk.vhhg.choredebt.div.page.BottomNavBar
import tk.vhhg.choredebt.div.page.DebtsCard
import tk.vhhg.choredebt.div.page.HistoryDateMarkerRow
import tk.vhhg.choredebt.div.page.HistoryListEntry
import tk.vhhg.choredebt.div.page.HistoryRow
import tk.vhhg.choredebt.div.page.NavItem
import tk.vhhg.choredebt.div.page.NoHistoryRow
import tk.vhhg.choredebt.div.page.ProfilePage
import tk.vhhg.choredebt.div.page.SplitterWidget
import tk.vhhg.choredebt.div.page.formatHistoryDateMarker
import tk.vhhg.choredebt.div.page.interleaveHistoryDateMarkers
import tk.vhhg.choredebt.div.page.localDate
import tk.vhhg.choredebt.div.sse.SseSnapshot
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryPage
import tk.vhhg.choredebt.model.HistoryTransaction
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.GetGroupPasswordService
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.GetThemesService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.debt.GetHistoryTransactionService
import tk.vhhg.choredebt.service.debt.GetLatestHistoryTransactionService
import tools.jackson.databind.json.JsonMapper
import java.time.LocalDate
import java.time.ZoneOffset

@Component
class DebtsCardFactory(
    private val getBalanceService: GetBalanceService,
    private val getGroupService: GetGroupService,
    private val getLatestHistoryTransactionService: GetLatestHistoryTransactionService,
    private val getHistoryTransactionService: GetHistoryTransactionService,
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

    fun snapshot(userId: PersonId, username: String, zone: ZoneOffset = ZoneOffset.UTC): SseSnapshot {
        val members = getGroupService(userId)
        val latest = members.firstOrNull()?.groupId?.let { latestHistory(it, zone) }
        return SseSnapshot(
            cards = mapOf(
                "debtsCard" to debtsCard(userId),
                "splitterWidget" to splitterWidget(userId),
                "nav" to navCard(),
                "profileCard" to profileCard(userId, username),
            ),
            latestTransactionId = latest?.first,
            latestHistoryJson = latest?.second,
        )
    }

    fun historyRow(
        tx: HistoryTransaction,
        zone: ZoneOffset = ZoneOffset.UTC,
        withExplicitOffset: Boolean = false,
    ): String = historyCard(tx, zone, withExplicitOffset).json

    fun historyDateMarker(day: LocalDate): String =
        historyDateMarkerCard(formatHistoryDateMarker(day)).json

    fun noHistoryRow(): String = noHistoryCard().json

    /**
     * Flattens a transaction page into DivKit card JSON strings, inserting date-marker cards
     * between calendar days in [zone]. [cursorTransactionId] seeds [previousDay] so the same day
     * continuing across a page boundary does not get a duplicate marker (normal order only).
     * [reverse] places markers after each day group for chat-style / reverseLayout lists.
     */
    fun buildHistoryListItems(
        page: HistoryPage,
        groupId: GroupId,
        cursorTransactionId: Long?,
        reverse: Boolean = false,
        zone: ZoneOffset = ZoneOffset.UTC,
    ): List<String> {
        val previousDay = cursorTransactionId?.let { cursor ->
            getHistoryTransactionService(groupId, cursor)?.createdAt?.let { localDate(it, zone) }
        }
        return interleaveHistoryDateMarkers(
            transactions = page.items,
            previousDay = previousDay,
            reverse = reverse,
            hasMore = page.nextCursor != null,
            zone = zone,
        ).map { entry ->
            when (entry) {
                is HistoryListEntry.DateMarker -> historyDateMarker(entry.day)
                is HistoryListEntry.Transaction -> historyRow(entry.tx, zone)
            }
        }
    }

    fun latestHistory(groupId: GroupId, zone: ZoneOffset = ZoneOffset.UTC): Pair<Long, String>? {
        val tx = getLatestHistoryTransactionService(groupId)
        return if (tx == null) {
            -1L to noHistoryRow()
        } else {
            tx.transactionId to historyRow(tx, zone, withExplicitOffset = true)
        }
    }

    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)

    private fun card(div: DivScope.() -> divkit.dsl.Div) = divan {
        data(logId = "scaffold", div = div())
    }

    private fun historyCard(
        tx: HistoryTransaction,
        zone: ZoneOffset,
        withExplicitOffset: Boolean,
    ) = divan {
        data(logId = "historyRow", div = HistoryRow(tx, zone, withExplicitOffset))
    }

    private fun historyDateMarkerCard(label: String) = divan {
        data(logId = "historyRow", div = HistoryDateMarkerRow(label))
    }

    private fun noHistoryCard() = divan {
        data(logId = "historyRow", div = NoHistoryRow())
    }
}
