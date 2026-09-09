package tk.vhhg.choredebt.div

import divkit.dsl.Div
import divkit.dsl.data
import divkit.dsl.divan
import divkit.dsl.scope.DivScope
import kotlin.test.Test
import kotlin.test.assertTrue
import tk.vhhg.choredebt.div.page.BottomNavBar
import tk.vhhg.choredebt.div.page.NavItem
import tk.vhhg.choredebt.log.AppMarkers
import tools.jackson.databind.json.JsonMapper
import io.github.oshai.kotlinlogging.KotlinLogging

class BottomNavBarTest {

    private val log = KotlinLogging.logger {}

    private val items = listOf(
        NavItem(id = "debts", label = "Debts"),
        NavItem(id = "history", label = "History"),
    )

    private fun card(div: DivScope.() -> Div) = divan {
        data(logId = "scaffold", div = div())
    }

    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)

    // --- Checkpoint 1: the generated card is well-formed and plumbs `currentDestination` + nav actions ---

    @Test
    fun testNavBarCardHasCurrentDestinationReferenceForEachItem() {
        val json = card { BottomNavBar(items) }.json
        for (id in items.map { it.id }) {
            assertTrue(
                json.contains("@{currentDestination == '$id' ? 1 : 0.5}"),
                "missing @{currentDestination} reference for '$id' in $json",
            )
        }
    }

    @Test
    fun testNavBarCardHasNavActionsForEachItem() {
        val json = card { BottomNavBar(items) }.json
        for (id in items.map { it.id }) {
            assertTrue(
                json.contains("choredebt://nav?tab=$id"),
                "missing nav action for '$id' in $json",
            )
        }
    }

    @Test
    fun testNavBarCardIsWellFormedDivCard() {
        val json = card { BottomNavBar(items) }.json
        assertTrue(json.contains("\"card\""), "missing card key: $json")
        assertTrue(json.contains("\"templates\""), "missing templates key: $json")
    }

    // --- Always-passing dump test: prints the generated card for manual inspection ---

    @Test
    fun testDumpNavBar() {
        log.debug(AppMarkers.LIVE) { card { BottomNavBar(items) }.json }
    }
}
