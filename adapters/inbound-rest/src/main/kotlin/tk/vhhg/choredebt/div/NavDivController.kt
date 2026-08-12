package tk.vhhg.choredebt.div

import divkit.dsl.*
import divkit.dsl.scope.DivScope
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.div.page.BottomNavBar
import tk.vhhg.choredebt.div.page.NavItem
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import tools.jackson.databind.json.JsonMapper

/**
 * Serves the bottom navigation bar as its own card, decoupled from any page response. Android fetches
 * it once per auth session and reuses it across destinations, so the bar stays identical when navigating.
 */
@RestController
class NavDivController(
    private val authRepository: AuthRepository,
) {

    @GetMapping("/div/nav")
    fun nav(
        @RequestHeader("Authorization") authorization: String?,
        @RequestHeader("X-App-Version") appVersion: String,
    ): String {
        requireUser(authorization)
        return card {
            BottomNavBar(
                items = listOf(
                    NavItem(id = "debts", label = "Debts"),
                    NavItem(id = "history", label = "History"),
                )
            )
        }.json
    }

    private fun requireUser(authorization: String?): PersonId =
        (extractUser(authorization)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tokens expired")).second

    private fun extractUser(authHeader: String?): Pair<String, PersonId>? = authHeader
        ?.split(" ")
        ?.let { parts -> if (parts[0] == "Bearer") parts.getOrNull(1) else null }
        ?.let { bearer -> authRepository.extractUsernameAndPersonId(bearer) }

    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)

    private fun card(div: DivScope.() -> Div) = divan {
        data(logId = "scaffold", div = div())
    }
}