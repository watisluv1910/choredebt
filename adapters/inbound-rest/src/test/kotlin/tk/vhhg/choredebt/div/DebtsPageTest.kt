package tk.vhhg.choredebt.div

import divkit.dsl.Div
import divkit.dsl.data
import divkit.dsl.divan
import divkit.dsl.scope.DivScope
import kotlin.test.Test
import kotlin.test.assertEquals
import tk.vhhg.choredebt.div.page.DebtsCard
import tk.vhhg.choredebt.div.page.HiddenDebts
import tk.vhhg.choredebt.div.page.ShownDebts
import tk.vhhg.choredebt.div.page.SplitterWidget
import tk.vhhg.choredebt.div.page.classifyDebts
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tools.jackson.databind.json.JsonMapper

class DebtsPageTest {

    private val me = Person(PersonId(1), "Me", GroupId(1), dative = "me", username = "me")
    private val alice = Person(PersonId(2), "Alice", GroupId(1), dative = "alice", username = "alice")
    private val bob = Person(PersonId(3), "Bob", GroupId(1), dative = "bob", username = "bob")

    private val balances = listOf(
        // type 1 (shown): Me owes Alice (amount < 0 => person1 owes person2)
        Balance(person1 = me, person2 = alice, amount = -100),
        // type 2 (hidden): Bob owes Me (amount > 0 => person2 owes person1)
        Balance(person1 = me, person2 = bob, amount = 30),
        // type 3 (hidden): Bob owes Alice (amount > 0 => person2 owes person1)
        Balance(person1 = alice, person2 = bob, amount = 50),
    )

    private fun card(div: DivScope.() -> Div) = divan {
        data(logId = "scaffold", div = div())
    }

    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)

    @Test
    fun testClassifyDebts() {
        val (shown, hidden) = classifyDebts(me.id, balances)
        assertEquals(listOf("You owe Alice: 100"), shown.map { it.text })
        assertEquals(
            listOf("Bob owes you: 30", "Bob owes Alice: 50"),
            hidden.map { it.text },
        )
    }

    @Test
    fun testDumpDebtsCard() {
        println(card { DebtsCard(me.id, balances) }.json)
    }

    @Test
    fun testDebtsCardContainsShownAndHidden() {
        val json = card { DebtsCard(me.id, balances) }.json
        assertEquals(true, json.contains("You owe Alice: 100"))
        assertEquals(true, json.contains("Bob owes you: 30"))
        assertEquals(true, json.contains("Bob owes Alice: 50"))
        assertEquals(true, json.contains("\"id\":\"debtsCard\"") || json.contains("debtsCard"))
    }

    @Test
    fun testDumpShownDebts() {
        println(card { ShownDebts(me.id, balances) }.json)
    }

    @Test
    fun testDumpHiddenDebts() {
        println(card { HiddenDebts(me.id, balances) }.json)
    }

    @Test
    fun testDumpSplitterWidget() {
        println(card { SplitterWidget(me.id, listOf(me, alice, bob)) }.json)
    }
}