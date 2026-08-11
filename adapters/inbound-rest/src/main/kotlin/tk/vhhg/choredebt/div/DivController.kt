package tk.vhhg.choredebt.div

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.div.page.MainPage
import tk.vhhg.choredebt.div.page.RootNavHost
import tk.vhhg.choredebt.div.page.RegisterPage
import tk.vhhg.choredebt.div.template.NavBar
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.service.GetGroupPasswordService
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.debt.GetHistoryService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import tools.jackson.databind.json.JsonMapper

@RestController
class DivController(
    private val authRepository: AuthRepository,
    private val getGroupService: GetGroupService,
    private val getHistoryService: GetHistoryService,
    private val getGroupPasswordService: GetGroupPasswordService,
    private val splitDebtService: SplitDebtService,
) {


    @GetMapping("/div")
    fun root(
        @RequestHeader("Authorization") authorization: String?,
        @RequestHeader("X-App-Version") appVersion: String,
    ): MainAndNavModel {
        val divan: Divan
        val navBarDivan: Divan?
        if (authorization == null) {
            divan = card { RegisterPage() }
            navBarDivan = null
        } else {
            divan = constructMainPage(authorization)
            navBarDivan = card { NavBar() }
        }
	println(divan.json)
        return MainAndNavModel(divan.json, navBarDivan?.json ?: "")
    }

    @GetMapping("/div/auth")
    fun authDiv(
        @RequestHeader("X-App-Version") appVersion: String
    ): String = card { RegisterPage() }.json

    @PatchMapping("/div")
    fun patch(
        @RequestHeader("Authorization") authHeader: String?,
        @RequestBody body: String,
        @RequestHeader("X-App-Version") appVersion: String,
    ): String {
        println("body $body")
        val cmd = DivCommand(body)
        println("${cmd.name}")
        when {
            cmd.name == "lr" -> {
                val username = cmd["username"] ?: throw ResponseStatusException(HttpStatus.I_AM_A_TEAPOT, "null username")
                val password = cmd["password"] ?: throw ResponseStatusException(HttpStatus.I_AM_A_TEAPOT, "null password")
                val groupPassword = cmd["grp"]?.let { it.ifBlank { null } }
                val tokens = if (cmd["lr"] == "r") {
                    authRepository.register(username, password, groupPassword)
                } else {
                    authRepository.login(username, password)
                }
                requireNotNull(tokens) {
                    throw ResponseStatusException(HttpStatus.TOO_EARLY, "tokens null")
                }
                val user = authRepository.extractUsernameAndPersonId(tokens.first)
                requireNotNull(user) {
                    throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "user null")
                }
                return divanPatch {
                    patch(changes = listOf(),
                        onAppliedActions = listOf(
                            action(
                                logId = "stokens",
                                url = url("choredebt://set-tokens?access=${tokens.first}&refresh=${tokens.second}")
                            )
                        )
                    )
                }.json.also(::println)
            }
            cmd.name == "split" -> {
                val user = extractUser(authHeader)
                requireNotNull(user) { throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid token") }

                val selectedJson = cmd["selected"] ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "null selected")
                val mapper = JsonMapper.builder().build()
                val selectedNames = mapper.readTree(selectedJson).map { it.get("name").asText() }
                    .filter { it != "↻" }

                val groupMembers = getGroupService(user.second)
                val nameToId = groupMembers.associateBy({ it.name }, { it.id })
                val obligors = selectedNames.mapNotNull { nameToId[it] }

                val money = cmd["money"]?.toLongOrNull()
                    ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid money")
                val reason = cmd["reason"] ?: ""

                val transaction = splitDebtService(user.second, obligors, money, reason)
                requireNotNull(transaction) {
                    throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "split failed")
                }

                val participants = selectedNames.joinToString(", ")
                return divanPatch {
//                    val insertAction = action(
//                        logId = "add_txn",
//                        typed = actionArrayInsertValue(
//                            value = dictValue(
//                                value = mapOf(
//                                    "reason" to "Transaction for $reason",
//                                    "total" to "Total: $money",
//                                    "eachAmount" to "Each pays: ${transaction.eachAmount}",
//                                    "participants" to "Participants: $participants"
//                                )
//                            ),
//                            variableName = "transactions"
//                        ).evaluate(
//                            index = expression("@{len(transactions)-1}")
//                        )
//                    )
//                    patch(
//                        changes = listOf(patchChange(id = "sparePatchTarget", items = listOf())),
//                        onAppliedActions = listOf(insertAction),
//                        onFailedActions = listOf(insertAction)
//                    )
                    patch(
                        changes = listOf(patchChange(id = "phr", items = listOf(
                            text("${transaction.eachAmount}"),
                            text(id = "phr", text = "")
                        )))
                    )
                }.json.also(::println)
            }
            else -> return divanPatch { patch(changes = listOf()) }.json.also(::println)
        }
    }

    private fun constructMainPage(
        // can only be a Bearer, otherwise 403
        authorization: String,
    ): Divan {
        authorization.split(" ").let { parts ->
            if (parts[0] == "Bearer") parts.getOrNull(1) else null
        }?.let { bearer ->
            authRepository.extractUsernameAndPersonId(bearer)
        }?.let { user ->
            return card { MainPage(user, getHistoryService, getGroupService, getGroupPasswordService) }
        }
        throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tokens expired")
    }

    private fun extractUser(authHeader: String?): Pair<String, PersonId>? = authHeader
        ?.split(" ")
        ?.let { parts -> if (parts[0] == "Bearer") parts.getOrNull(1) else null }
        ?.let { bearer -> authRepository.extractUsernameAndPersonId(bearer) }

    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)

    private fun card(div: DivScope.() -> Div) = divan {
        data(
            logId = "scaffold",
            div = div()
        )
    }

    private fun patch(
        id: String = "scaffold",
        page: DivScope.() -> Div
    ) = divanPatch {
        patch(
            changes = listOf(
                patchChange(
                    id = id,
                    items = listOf(page())
                )
            )
        )
    }

}
