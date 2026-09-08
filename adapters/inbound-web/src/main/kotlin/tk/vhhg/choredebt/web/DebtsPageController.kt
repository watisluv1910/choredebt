package tk.vhhg.choredebt.web

import org.springframework.http.MediaType
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import java.math.BigDecimal
import java.math.RoundingMode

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
        fill(user.personId, model)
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
        fill(user.personId, model)
        return "fragments/debts :: panel"
    }

    /**
     * Split an amount among selected members and return the debts panel.
     *
     * Serves `POST /app/debts/split`. Parses `amount` with
     * [parseAmount][parseAmount]. Does nothing when the amount is invalid
     * or `members` is empty.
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
    ): String {
        val cents = parseAmount(amount)
        val ids = members.orEmpty().map(::PersonId)
        if (cents != null && ids.isNotEmpty()) {
            splitDebtService(user.personId, ids, cents, reason.orEmpty())
        }
        fill(user.personId, model)
        return "fragments/debts :: panel"
    }

    /**
     * Record that each selected member owes the given amount, then return the debts panel.
     *
     * Serves `POST /app/debts/each`. Parses `amount` with
     * [parseAmount][parseAmount]. Does nothing when the amount is invalid
     * or `members` is empty.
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
    ): String {
        val cents = parseAmount(amount)
        val ids = members.orEmpty().map(::PersonId)
        if (cents != null && ids.isNotEmpty()) {
            eachOweService(user.personId, ids, cents, reason.orEmpty())
        }
        fill(user.personId, model)
        return "fragments/debts :: panel"
    }

    /**
     * Open a Server-Sent Events stream for live debts and chores updates.
     *
     * Serves `GET /app/events` as `text/event-stream`.
     * Registers the emitter on [WebSseHub]. Timeout `0` tells the
     * servlet container not to time the async request out.
     *
     * @param user current browser user.
     *
     * @return registered [SseEmitter].
     */
    @GetMapping("/app/events", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun events(user: WebUser): SseEmitter {
        val emitter = SseEmitter(0L)
        sseHub.register(user.personId, emitter)
        return emitter
    }

    private fun fill(personId: PersonId, model: Model) {
        model.addAttribute("balances", getBalanceService(personId))
        model.addAttribute("members", getGroupService(personId))
        model.addAttribute("nav", "/app/debts")
    }

    companion object {
        /**
         * Parse a money string into integer cents.
         *
         * Splits on `+` and sums the parts. Commas are treated as decimal
         * separators. Each part is rounded half-up to two fraction digits, then
         * multiplied by 100. Returns `null` if any part is not a number
         * or the sum cannot be represented as a `long`.
         *
         * @param value raw form field.
         *
         * @return amount in cents, or `null` when parsing fails.
         */
        fun parseAmount(value: String): Long? = try {
            value.split('+').sumOf { part ->
                BigDecimal(part.trim().replace(',', '.'))
                    .setScale(2, RoundingMode.HALF_UP)
                    .multiply(BigDecimal(100))
                    .longValueExact()
            }
        } catch (_: Exception) {
            null
        }
    }
}
