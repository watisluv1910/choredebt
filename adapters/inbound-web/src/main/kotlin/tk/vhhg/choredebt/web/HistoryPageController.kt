package tk.vhhg.choredebt.web

import jakarta.servlet.http.HttpServletRequest
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.chore.GetGroupChoreSettingsService
import tk.vhhg.choredebt.service.debt.CancelDebtTransactionService
import tk.vhhg.choredebt.service.debt.GetHistoryPageService
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Browser debt-history page with cursor pagination, filters, and last-transaction cancel.
 *
 * Owns `GET /app/history` and `POST /app/history/cancel`. Dates are shown and
 * filtered in the group's time zone.
 * Requires a valid session cookie (see [WebAuthInterceptor]).
 *
 */
@Controller
@Suppress("SpringMVCViewInspection")
class HistoryPageController(
    private val getHistoryPageService: GetHistoryPageService,
    private val cancelDebtTransactionService: CancelDebtTransactionService,
    private val getGroupService: GetGroupService,
    private val getGroupChoreSettingsService: GetGroupChoreSettingsService,
) {
    /**
     * Render a page of debt history for the signed-in user.
     *
     * Serves `GET /app/history`. `cursor` is a transaction id
     * consumed by [tk.vhhg.choredebt.service.debt.GetHistoryPageService];
     * each page contains at most 20 matching transactions. Optional
     * `author`, `participant`, `from`, and `to` filter
     * the list. `expanded=1` keeps the filter disclosure open.
     * HTMX requests receive the panel fragment.
     *
     * @param user current browser user resolved by the interceptor.
     * @param cursor exclusive transaction-id cursor, or `null` for the first page.
     * @param author person id of the transaction author, or empty.
     * @param participant person ids of selected operation participants, or empty.
     * @param from `dd.MM.yyyy HH:mm` lower bound (parts after `dd` optional).
     * @param to `dd.MM.yyyy HH:mm` upper bound (parts after `dd` optional).
     * @param expanded `1` keeps the filter open after apply/reset.
     * @param request used to detect HTMX (`HX-Request`).
     * @param model Thymeleaf model.
     *
     * @return template name `history`, or fragment `fragments/history :: panel`.
     */
    @GetMapping("/app/history")
    fun history(
        user: WebUser,
        @RequestParam(required = false) cursor: Long?,
        @RequestParam(required = false) author: String?,
        @RequestParam(required = false) participant: List<String>?,
        @RequestParam(required = false) from: String?,
        @RequestParam(required = false) to: String?,
        @RequestParam(required = false) expanded: String?,
        request: HttpServletRequest,
        model: Model,
    ): String {
        val now = ZonedDateTime.now(zone(user))
        fill(
            user,
            cursor,
            HistoryFilter.parse(author, participant?.joinToString(","), from, to, expanded == "1", now),
            now.zone,
            model,
        )
        return if (request.getHeader("HX-Request") != null) {
            "fragments/history :: panel"
        } else {
            "history"
        }
    }

    /**
     * Cancel the latest debt transaction and return the history panel.
     *
     * Serves `POST /app/history/cancel`. Reloads the first filtered page
     * (cursor `null`). Sets `cancelNotice` to `ok` when
     * the transaction was removed, or `denied` when the confirmed transaction
     * is no longer the latest one or the actor did not add it.
     *
     * @param user current browser user.
     * @param transactionId transaction shown in the confirmation dialog.
     * @param author preserved filter field.
     * @param participant preserved participant filter fields.
     * @param from preserved filter field.
     * @param to preserved filter field.
     * @param expanded preserved filter disclosure state.
     * @param model Thymeleaf model.
     *
     * @return fragment `fragments/history :: panel`.
     */
    @PostMapping("/app/history/cancel")
    fun cancel(
        user: WebUser,
        @RequestParam transactionId: Long,
        @RequestParam(required = false) author: String?,
        @RequestParam(required = false) participant: List<String>?,
        @RequestParam(required = false) from: String?,
        @RequestParam(required = false) to: String?,
        @RequestParam(required = false) expanded: String?,
        model: Model,
    ): String {
        val removed = cancelDebtTransactionService(user.personId, transactionId)
        val now = ZonedDateTime.now(zone(user))
        fill(
            user,
            null,
            HistoryFilter.parse(author, participant?.joinToString(","), from, to, expanded == "1", now),
            now.zone,
            model,
        )
        if (removed != null) {
            model.addAttribute("cancelNotice", "ok")
            model.addAttribute("cancelledReason", removed.firstOrNull()?.reason.orEmpty())
            model.addAttribute("cancelledLines", removed.map(WebFormats::operationLine))
        } else {
            model.addAttribute("cancelNotice", "denied")
        }
        return "fragments/history :: panel"
    }

    private fun zone(user: WebUser): ZoneId =
        getGroupChoreSettingsService(user.personId)?.zoneId ?: HistoryDateTime.ZONE

    private fun fill(user: WebUser, cursor: Long?, filter: HistoryFilter, zone: ZoneId, model: Model) {
        model.addAttribute(
            "page",
            HistoryFilter.loadPage(getHistoryPageService, user.personId, cursor, filter),
        )
        model.addAttribute("filter", filter)
        model.addAttribute("zone", zone)
        val members = getGroupService(user.personId).sortedBy { it.name }
        model.addAttribute("members", members)
        model.addAttribute(
            "participantSummary",
            members.filter { filter.participantSelected(it.id.value) }.joinToString(", ") { it.name },
        )
        model.addAttribute("cancellable", cancelDebtTransactionService.peek(user.personId))
        model.addAttribute("nav", "/app/history")
    }
}
