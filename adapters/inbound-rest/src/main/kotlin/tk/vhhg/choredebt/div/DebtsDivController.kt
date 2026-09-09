package tk.vhhg.choredebt.div

import divkit.dsl.action
import divkit.dsl.divanPatch
import divkit.dsl.patch
import divkit.dsl.patchChange
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.service.GetGroupService
import io.github.oshai.kotlinlogging.KotlinLogging
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.GetHistoryPageService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import tools.jackson.databind.json.JsonMapper
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Serve authenticated DivKit history paging and command downloads.
 *
 * Endpoints:
 *
 * - `GET /div/history` – cursor-paginated history card JSON
 * - `POST /div/command` – `split`, `each`, and `logout`
 *
 * Requires `X-App-Version`. History also reads optional `X-Timezone`.
 *
 */
@RestController
class DebtsDivController(
    private val authRepository: AuthRepository,
    private val getGroupService: GetGroupService,
    private val splitDebtService: SplitDebtService,
    private val eachOweService: EachOweService,
    private val getHistoryPageService: GetHistoryPageService,
    private val cardsFactory: DebtsCardFactory,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Return one page of history cards.
     *
     * Serves `GET /div/history`. Missing or expired Bearer tokens are `401`.
     * `limit` defaults to 20 and is clamped to `1..100`. An empty first page
     * (or a user with no group) returns a single `NoHistoryRow` card.
     * `reverse=true` places date markers after each day group for chat-style lists.
     *
     * @param authorization `Authorization: Bearer` header.
     * @param appVersion    required `X-App-Version` header.
     * @param timezone      optional `X-Timezone` offset.
     * @param cursor        last `transactionId` from the previous page, or `null` for the start.
     * @param limit         requested page size.
     * @param reverse       date-marker placement for reverse-layout lists.
     *
     * @return card JSON strings and the next cursor.
     */
    @GetMapping("/div/history")
    fun history(
        @RequestHeader("Authorization") authorization: String?,
        @RequestHeader("X-App-Version") appVersion: String,
        @RequestHeader(value = "X-Timezone", required = false) timezone: String? = null,
        @RequestParam(required = false) cursor: Long?,
        @RequestParam(required = false) limit: Long?,
        @RequestParam(required = false, defaultValue = "false") reverse: Boolean,
    ): HistoryPageDTO {
        val userId = requireUser(authorization)
        log.debug(AppMarkers.HISTORY) { "div GET /div/history cursor=$cursor" }
        val zone = parseTimezoneHeader(timezone)
        val clampedLimit = (limit ?: 20L).coerceIn(1L, 100L).toInt()
        val page = getHistoryPageService(userId, cursor, clampedLimit)
        if (cursor == null && page.items.isEmpty()) {
            return HistoryPageDTO(
                items = listOf(cardsFactory.noHistoryRow()),
                nextCursor = page.nextCursor,
            )
        }
        val groupId = getGroupService(userId).firstOrNull()?.groupId
            ?: return HistoryPageDTO(
                items = listOf(cardsFactory.noHistoryRow()),
                nextCursor = null,
            )
        return HistoryPageDTO(
            items = cardsFactory.buildHistoryListItems(page, groupId, cursor, reverse, zone),
            nextCursor = page.nextCursor,
        )
    }

    /**
     * Execute a DivKit download command.
     *
     * Serves `POST /div/command`. `logout` does not require a token and returns
     * a patch whose `onAppliedActions` use `choredebt://drop-tokens`.
     * `split` and `each` require a Bearer token; they parse `amount`,
     * `reason`, and comma-separated `names`. Amounts may be sums (`1+2`)
     * with comma or dot decimals, stored as cents. Other command names still require auth
     * and then return an empty patch.
     *
     * @param body          [DivCommand] path string.
     * @param authorization `Authorization` header (skipped for `logout`).
     * @param appVersion    required `X-App-Version` header.
     *
     * @return DivKit patch JSON.
     */
    @PostMapping("/div/command")
    fun command(
        @RequestBody body: String,
        @RequestHeader("Authorization") authorization: String?,
        @RequestHeader("X-App-Version") appVersion: String,
    ): String {
        val cmd = DivCommand(body)
        if (cmd.name == "logout") {
            log.debug(AppMarkers.AUTH) { "div command logout" }
            return logoutCommandPatch()
        }
        val userId = requireUser(authorization)
        log.debug(AppMarkers.DEBT) { "div command name=${cmd.name}" }
        when (cmd.name) {
            "split" -> handleSplit(userId, cmd)
            "each" -> handleEach(userId, cmd)
        }
        return emptyCommandPatch()
    }

    private fun handleSplit(userId: PersonId, cmd: DivCommand) {
        val (obligors, money, reason) = parseDebtCommand(userId, cmd)
        splitDebtService(userId, obligors, money, reason)
            ?: run {
                log.error(AppMarkers.DEBT) { "div split failed" }
                throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "split failed")
            }
    }

    private fun handleEach(userId: PersonId, cmd: DivCommand) {
        val (obligors, money, reason) = parseDebtCommand(userId, cmd)
        eachOweService(userId, obligors, money, reason)
            ?: run {
                log.error(AppMarkers.DEBT) { "div each failed" }
                throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "each failed")
            }
    }

    private fun parseDebtCommand(
        userId: PersonId,
        cmd: DivCommand,
    ): Triple<List<PersonId>, Long, String> {
        val selectedNames = (cmd["names"] ?: "")
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val nameToId = getGroupService(userId).associateBy({ it.name }, { it.id })
        val obligors = selectedNames.mapNotNull { nameToId[it] }

        val money = cmd["amount"]
            ?.let(::parseAmount)
            ?: run {
                log.warn(AppMarkers.DEBT) { "div command invalid amount" }
                throw ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid amount")
            }
        val reason = cmd["reason"] ?: ""

        return Triple(obligors, money, reason)
    }

    companion object {
        /** Scale from display units to stored integer cents. */
        const val CENTS_IN_UNIT = 100
    }

    private fun parseAmount(value: String): Long? {
        return try {
            value.split('+')
                .sumOf { part ->
                    BigDecimal(part.trim().replace(',', '.'))
                        .setScale(2, RoundingMode.HALF_UP)
                        .multiply(BigDecimal(CENTS_IN_UNIT))
                        .longValueExact()
                }
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun requireUser(authorization: String?): PersonId {
        val extracted = extractUser(authorization)
        if (extracted == null) {
            log.warn(AppMarkers.AUTH) { "div unauthorized" }
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tokens expired")
        }
        return extracted.second
    }

    private fun extractUser(authHeader: String?): Pair<String, PersonId>? = authHeader
        ?.split(" ")
        ?.let { parts -> if (parts[0] == "Bearer") parts.getOrNull(1) else null }
        ?.let { bearer -> authRepository.extractUsernameAndPersonId(bearer) }
        ?.also { (_, personId) -> LogContext.setPerson(personId) }
}

/**
 * Empty DivKit patch used when a `POST /div/command` should not change the card.
 *
 * @return patch JSON with a no-op change id `nonexistent`
 */
internal fun emptyCommandPatch(): String = JsonMapper.builder().build().writeValueAsString(
    divanPatch {
        patch(
            changes = listOf(
                patchChange(
                    id = "nonexistent",
                    items = emptyList()
                )
            ),
            onAppliedActions = emptyList(),
            onFailedActions = emptyList(),
        )
    }
)

/**
 * Logout patch for `POST /div/command` with name `logout`.
 *
 * `onAppliedActions` contain `choredebt://drop-tokens`.
 *
 * @return patch JSON that clears client tokens
 */
internal fun logoutCommandPatch(): String = JsonMapper.builder().build().writeValueAsString(
    divanPatch {
        patch(
            changes = listOf(
                patchChange(
                    id = "nonexistent",
                    items = emptyList()
                )
            ),
            onAppliedActions = listOf(
                action(
                    logId = "logout",
                    url = divUrl("choredebt://drop-tokens"),
                )
            ),
            onFailedActions = emptyList(),
        )
    }
)
