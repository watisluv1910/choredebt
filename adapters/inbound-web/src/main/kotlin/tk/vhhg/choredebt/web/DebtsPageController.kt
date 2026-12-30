package tk.vhhg.choredebt.web

import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tk.vhhg.choredebt.model.MoneyRules
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.Transaction
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.debt.SplitDebtService

/**
 * Browser debts page: balances, split/each forms, and the live-update SSE stream.
 *
 * Owns `GET /app/debts`, `GET /app/debts/fragment`,
 * `POST /app/debts/split`, `POST /app/debts/each`,
 * and `GET /app/events`.
 * Requires a valid session cookie (see [WebAuthInterceptor]).
 *
 */
@Controller
@Suppress("SpringMVCViewInspection")
class DebtsPageController(
    private val getBalanceService: GetBalanceService,
    private val getGroupService: GetGroupService,
    private val splitDebtService: SplitDebtService,
    private val eachOweService: EachOweService,
    private val sseHub: WebSseHub,
) {
    /**
     * Render the debts page for the signed-in user.
     *
     * Serves `GET /app/debts` with balances and split/each forms.
     * Requires a valid session cookie (see [WebAuthInterceptor]).
     *
     * @param user current browser user resolved by the interceptor.
     * @param model Thymeleaf model.
     *
     * @return template name `debts`.
     */
    @GetMapping("/app/debts")
    fun debts(user: WebUser, model: Model): String {
        fill(user.personId, model, DebtForm())
        return "debts"
    }

    /**
     * Render the debts panel fragment for partial refresh.
     *
     * Serves `GET /app/debts/fragment`.
     *
     * @param user current browser user resolved by the interceptor.
     * @param model Thymeleaf model.
     *
     * @return fragment `fragments/debts :: panel`.
     */
    @GetMapping("/app/debts/fragment")
    fun fragment(user: WebUser, model: Model): String {
        fill(user.personId, model, DebtForm())
        return "fragments/debts :: panel"
    }

    /**
     * Split an amount among selected members and return the debts panel.
     *
     * Serves `POST /app/debts/split`. A rejected operation keeps the typed
     * values and sets model `debtError`.
     *
     * @param user current browser user (the creditor).
     * @param amount decimal amount, optionally a `+`-sum of parts.
     * @param reason optional description; `null` is stored as empty.
     * @param members person ids to split among.
     * @param model Thymeleaf model.
     *
     * @return fragment `fragments/debts :: panel`.
     */
    @PostMapping("/app/debts/split")
    fun split(
        user: WebUser,
        @RequestParam amount: String,
        @RequestParam(required = false) reason: String?,
        @RequestParam(required = false) members: List<Int>?,
        model: Model,
    ): String = record(user, DebtForm(amount, reason.orEmpty(), members.orEmpty().toSet()), model) { ids, cents, text ->
        splitDebtService(user.personId, ids, cents, text)
    }

    /**
     * Record that each selected member owes the given amount, then return the debts panel.
     *
     * Serves `POST /app/debts/each`. A rejected operation keeps the typed
     * values and sets model `debtError`.
     *
     * @param user current browser user (the creditor).
     * @param amount decimal amount, optionally a `+`-sum of parts.
     * @param reason optional description; `null` is stored as empty.
     * @param members person ids that each owe `amount`.
     * @param model Thymeleaf model.
     *
     * @return fragment `fragments/debts :: panel`.
     */
    @PostMapping("/app/debts/each")
    fun each(
        user: WebUser,
        @RequestParam amount: String,
        @RequestParam(required = false) reason: String?,
        @RequestParam(required = false) members: List<Int>?,
        model: Model,
    ): String = record(user, DebtForm(amount, reason.orEmpty(), members.orEmpty().toSet()), model) { ids, cents, text ->
        eachOweService(user.personId, ids, cents, text)
    }

    /**
     * Open a Server-Sent Events stream for live debts and chores updates.
     *
     * Serves `GET /app/events` as `text/event-stream`.
     * Registers the emitter on [WebSseHub]. Timeout `0` tells the
     * servlet container not to time the async request out. The response sets
     * `X-Accel-Buffering: no` so proxies do not buffer the stream.
     *
     * @param user current browser user.
     *
     * @return registered [SseEmitter] body.
     */
    @GetMapping("/app/events", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun events(user: WebUser): ResponseEntity<SseEmitter> {
        val emitter = SseEmitter(0L)
        sseHub.register(user.personId, emitter)
        return ResponseEntity.ok()
            .header("X-Accel-Buffering", "no")
            .contentType(MediaType.TEXT_EVENT_STREAM)
            .body(emitter)
    }

    private fun record(
        user: WebUser,
        form: DebtForm,
        model: Model,
        save: (List<PersonId>, Long, String) -> Transaction?,
    ): String {
        val cents = MoneyRules.parse(form.amount)
        val error = when {
            cents == null || cents == 0L -> "Некорректная сумма"
            form.memberIds.none { it != user.personId.value } -> "Выберите хотя бы одного участника, кроме себя"
            save(form.memberIds.map(::PersonId), cents, form.reason.trim()) == null -> "Не удалось сохранить операцию"
            else -> null
        }
        if (error != null) model.addAttribute("debtError", error)
        fill(user.personId, model, if (error == null) DebtForm() else form)
        return "fragments/debts :: panel"
    }

    private fun fill(personId: PersonId, model: Model, form: DebtForm) {
        model.addAttribute("balances", getBalanceService(personId))
        model.addAttribute("members", getGroupService(personId))
        model.addAttribute("form", form)
        model.addAttribute("nav", "/app/debts")
    }
}
