package tk.vhhg.choredebt.div

import divkit.dsl.*
import divkit.dsl.scope.DivScope
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.div.page.HiddenDebts
import tk.vhhg.choredebt.div.page.HistoryRow
import tk.vhhg.choredebt.div.page.ShownDebts
import tk.vhhg.choredebt.div.page.SplitterWidget
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.debt.GetHistoryService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import tools.jackson.databind.json.JsonMapper

@RestController
class DebtsDivController(
    private val authRepository: AuthRepository,
    private val getBalanceService: GetBalanceService,
    private val getGroupService: GetGroupService,
    private val splitDebtService: SplitDebtService,
    private val getHistoryService: GetHistoryService,
) {

    @GetMapping("/div/debts")
    fun debts(
        @RequestHeader("Authorization") authorization: String?,
        @RequestHeader("X-App-Version") appVersion: String,
    ): DebtsPageModel = buildDebtsPage(requireUser(authorization))

    @GetMapping("/div/history")
    fun history(
        @RequestHeader("Authorization") authorization: String?,
        @RequestHeader("X-App-Version") appVersion: String,
        @RequestParam(required = false) cursor: Long?,
        @RequestParam(required = false) limit: Long?,
    ): HistoryPageDTO {
        val userId = requireUser(authorization)
        val clampedLimit = (limit ?: 20L).coerceIn(1L, 100L).toInt()
        val page = getHistoryService(userId, cursor, clampedLimit)
        return HistoryPageDTO(
            items = page.items.map { op -> historyCard(op).json },
            nextCursor = page.nextCursor,
        )
    }

    @PostMapping("/div/command")
    fun command(
        @RequestBody body: String,
        @RequestHeader("Authorization") authorization: String?,
        @RequestHeader("X-App-Version") appVersion: String,
    ): DebtsPageModel {
        val userId = requireUser(authorization)
        val cmd = DivCommand(body)
        if (cmd.name == "split") {
            handleSplit(userId, cmd)
        }
        // "each" is deferred for now; unknown commands just return the current page unchanged.
        return buildDebtsPage(userId)
    }

    private fun handleSplit(userId: PersonId, cmd: DivCommand) {
        val selectedNames = (cmd["names"] ?: "")
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val nameToId = getGroupService(userId).associateBy({ it.name }, { it.id })
        val obligors = selectedNames.mapNotNull { nameToId[it] }

        val money = cmd["amount"]?.toLongOrNull()
            ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid amount")
        val reason = cmd["reason"] ?: ""

        splitDebtService(userId, obligors, money, reason)
            ?: throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "split failed")
    }

    private fun requireUser(authorization: String?): PersonId =
        (extractUser(authorization)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tokens expired")).second

    private fun buildDebtsPage(userId: PersonId): DebtsPageModel {
        val balances = getBalanceService(userId)
        val members = getGroupService(userId)
        return DebtsPageModel(
            shownDebts = card { ShownDebts(userId, balances) }.json,
            hiddenDebts = card { HiddenDebts(userId, balances) }.json,
            splitterWidget = card { SplitterWidget(userId, members) }.json,
        )
    }

    private fun extractUser(authHeader: String?): Pair<String, PersonId>? = authHeader
        ?.split(" ")
        ?.let { parts -> if (parts[0] == "Bearer") parts.getOrNull(1) else null }
        ?.let { bearer -> authRepository.extractUsernameAndPersonId(bearer) }

    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)

    private fun card(div: DivScope.() -> Div) = divan {
        data(logId = "scaffold", div = div())
    }

    private fun historyCard(op: DebtOperation) = divan {
        data(logId = "historyRow", div = HistoryRow(op))
    }
}
