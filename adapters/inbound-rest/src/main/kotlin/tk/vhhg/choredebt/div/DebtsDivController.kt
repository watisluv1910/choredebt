package tk.vhhg.choredebt.div

import divkit.dsl.action
import divkit.dsl.divanPatch
import divkit.dsl.patch
import divkit.dsl.patchChange
import divkit.dsl.url
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.GetHistoryPageService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import tools.jackson.databind.json.JsonMapper
import java.math.BigDecimal
import java.math.RoundingMode

@RestController
class DebtsDivController(
    private val authRepository: AuthRepository,
    private val getGroupService: GetGroupService,
    private val splitDebtService: SplitDebtService,
    private val eachOweService: EachOweService,
    private val getHistoryPageService: GetHistoryPageService,
    private val cardsFactory: DebtsCardFactory,
) {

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

    @PostMapping("/div/command")
    fun command(
        @RequestBody body: String,
        @RequestHeader("Authorization") authorization: String?,
        @RequestHeader("X-App-Version") appVersion: String,
    ): String {
        val cmd = DivCommand(body)
        if (cmd.name == "logout") return logoutCommandPatch()
        val userId = requireUser(authorization)
        when (cmd.name) {
            "split" -> handleSplit(userId, cmd)
            "each" -> handleEach(userId, cmd)
        }
        return emptyCommandPatch()
    }

    private fun handleSplit(userId: PersonId, cmd: DivCommand) {
        val (obligors, money, reason) = parseDebtCommand(userId, cmd)
        splitDebtService(userId, obligors, money, reason)
            ?: throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "split failed")
    }

    private fun handleEach(userId: PersonId, cmd: DivCommand) {
        val (obligors, money, reason) = parseDebtCommand(userId, cmd)
        eachOweService(userId, obligors, money, reason)
            ?: throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "each failed")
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
            ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid amount")
        val reason = cmd["reason"] ?: ""

        return Triple(obligors, money, reason)
    }

    companion object {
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

    private fun requireUser(authorization: String?): PersonId =
        (extractUser(authorization)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tokens expired")).second

    private fun extractUser(authHeader: String?): Pair<String, PersonId>? = authHeader
        ?.split(" ")
        ?.let { parts -> if (parts[0] == "Bearer") parts.getOrNull(1) else null }
        ?.let { bearer -> authRepository.extractUsernameAndPersonId(bearer) }
}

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
                    url = url("choredebt://drop-tokens"),
                )
            ),
            onFailedActions = emptyList(),
        )
    }
)
