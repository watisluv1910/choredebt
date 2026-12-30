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
import tk.vhhg.choredebt.service.AppProperties
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.GetThemesService
import tk.vhhg.choredebt.service.IssueGroupInvitationService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.debt.GetHistoryTransactionService
import tk.vhhg.choredebt.service.debt.GetLatestHistoryTransactionService
import tools.jackson.databind.json.JsonMapper
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Builds DivKit card JSON for debts, splitter, nav, profile, and history rows.
 *
 * [snapshot] is the `snapshot` SSE payload. History helpers feed
 * `GET /div/history` and `debts.update` latest-row JSON.
 *
 * @param getBalanceService pairwise balances for [debtsCard]
 * @param getGroupService members for splitter and history group id
 * @param getLatestHistoryTransactionService newest transaction for SSE
 * @param getHistoryTransactionService cursor transaction when paging
 * @param issueGroupInvitationService invitation link on the profile card
 * @param getThemesService palettes on the profile card
 * @param appProperties public address used in the invitation link
 */
@Component
class DebtsCardFactory(
    private val getBalanceService: GetBalanceService,
    private val getGroupService: GetGroupService,
    private val getLatestHistoryTransactionService: GetLatestHistoryTransactionService,
    private val getHistoryTransactionService: GetHistoryTransactionService,
    private val issueGroupInvitationService: IssueGroupInvitationService,
    private val getThemesService: GetThemesService,
    private val appProperties: AppProperties,
) {

    /**
     * DivKit JSON for the current user's balance list.
     *
     * @param userId viewer
     *
     * @return card JSON
     */
    fun debtsCard(userId: PersonId): String {
        val balances = getBalanceService(userId)
        return card { DebtsCard(userId, balances) }.json
    }

    /**
     * DivKit JSON for the split / each pager.
     *
     * @param userId viewer (group membership)
     *
     * @return card JSON
     */
    fun splitterWidget(userId: PersonId): String {
        val members = getGroupService(userId)
        return card { SplitterWidget(members) }.json
    }

    /**
     * Bottom nav card with `choredebt://nav?tab=` actions for
     * `profile`, `debts`, and `history`.
     *
     * @return card JSON
     */
    fun navCard(): String = card {
        BottomNavBar(
            items = listOf(
                NavItem(id = "profile", label = "divkit-asset://profile.svg"),
                NavItem(id = "debts", label = "divkit-asset://finance.svg"),
                NavItem(id = "history", label = "divkit-asset://history.svg"),
            )
        )
    }.json

    /**
     * Profile card: username, invitation link, themes (`choredebt://set-theme`),
     * and logout download `logout`.
     *
     * @param userId viewer
     * @param username display name
     *
     * @return card JSON
     */
    fun profileCard(userId: PersonId, username: String): String = card {
        ProfilePage(
            username = username,
            invitationUrl = issueGroupInvitationService.current(userId)
                ?.let { appProperties.invitationUrl(it.token) }
                .orEmpty(),
            themes = getThemesService(),
        )
    }.json

    /**
     * Full-screen bootstrap payload for SSE event `snapshot`.
     *
     * `cards` keys: `debtsCard`, `splitterWidget`, `nav`, `profileCard`.
     * When the group has no transactions, `latestTransactionId` is `-1` and
     * `latestHistoryJson` is a `NoHistoryRow`. With no group members both latest
     * fields are `null`.
     *
     * @param userId viewer
     * @param username display name on the profile card
     * @param zone offset for history timestamps (`X-Timezone`)
     *
     * @return snapshot sent as the first SSE event
     */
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

    /**
     * One history transaction as DivKit JSON (`logId` `historyRow`).
     *
     * @param tx transaction to render
     * @param zone timestamp zone
     * @param withExplicitOffset when `true`, appends a `GMT±N` suffix (SSE / cache)
     *
     * @return card JSON
     */
    fun historyRow(
        tx: HistoryTransaction,
        zone: ZoneOffset = ZoneOffset.UTC,
        withExplicitOffset: Boolean = false,
    ): String = historyCard(tx, zone, withExplicitOffset).json

    /**
     * Calendar-day separator card for the history list.
     *
     * @param day local date whose label is formatted in Russian
     *
     * @return card JSON
     */
    fun historyDateMarker(day: LocalDate): String =
        historyDateMarkerCard(formatHistoryDateMarker(day)).json

    /**
     * Empty-history placeholder card.
     *
     * @return card JSON
     */
    fun noHistoryRow(): String = noHistoryCard().json

    /**
     * Flattens a transaction page into DivKit card JSON strings, inserting date-marker cards
     * between calendar days in `zone`.
     *
     * `cursorTransactionId` seeds the previous calendar day so the same day continuing
     * across a page boundary does not get a duplicate marker (normal order only).
     * `reverse` places markers after each day group for chat-style / reverseLayout lists.
     *
     * @param page transactions and next cursor
     * @param groupId group used to look up the cursor transaction
     * @param cursorTransactionId `transactionId` echoed from the previous page, or `null`
     * @param reverse date-marker placement
     * @param zone `X-Timezone` offset
     *
     * @return JSON strings for list items, in page order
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

    /**
     * Newest history row for SSE `debts.update` / `snapshot`.
     *
     * No transactions: `-1` paired with [noHistoryRow].
     *
     * @param groupId group whose latest transaction is loaded
     * @param zone timestamp zone
     *
     * @return transaction id and card JSON
     */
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
