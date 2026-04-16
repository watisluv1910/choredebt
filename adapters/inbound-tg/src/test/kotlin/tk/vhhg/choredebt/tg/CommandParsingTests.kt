package tk.vhhg.choredebt.tg

import org.telegram.telegrambots.meta.api.objects.Chat
import org.telegram.telegrambots.meta.api.objects.Message
import org.telegram.telegrambots.meta.api.objects.Update
import org.telegram.telegrambots.meta.api.objects.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommandParsingTests {

    private val parser = CommandParser()

    private fun buildUpdate(text: String): Update {
        val update = Update()
        val message = Message()

        message.text = text
        message.chat = Chat().apply { id = 1L }
        message.from = User().apply { userName = "tester" }

        update.message = message
        return update
    }

    @Test
    fun testStartCommand() {
        val cmd = parser.parse(buildUpdate("/start"))

        assertTrue(cmd is StartCommand)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testHelpCommand() {
        val cmd = parser.parse(buildUpdate("/help"))

        assertTrue(cmd is HelpCommand)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testBalanceCommand() {
        val cmd = parser.parse(buildUpdate("/balance"))

        assertTrue(cmd is BalanceCommand)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testCancelCommand() {
        val cmd = parser.parse(buildUpdate("/cancel"))

        assertTrue(cmd is CancelCommand)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testHistoryWithoutDays() {
        val cmd = parser.parse(buildUpdate("/history"))

        assertTrue(cmd is HistoryCommand)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
        assertNull(cmd.days)
    }

    @Test
    fun testHistoryWithDays() {
        val cmd = parser.parse(buildUpdate("/history 7"))

        assertTrue(cmd is HistoryCommand)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
        assertEquals(7L, cmd.days)
    }

    @Test
    fun testEachCommandBasic() {
        val cmd = parser.parse(buildUpdate("/each #person2 #person1 93 три  варенья с сыром"))

        assertTrue(cmd is EachCommand)

        assertEquals(listOf("person2", "person1"), cmd.obligors)
        assertEquals(9300L, cmd.amount)
        assertEquals("три варенья с сыром", cmd.reason)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testEachCommandWithDecimal() {
        val cmd = parser.parse(buildUpdate("/each #p1 #p2 557.52 something"))

        assertTrue(cmd is EachCommand)
        assertEquals(55752L, cmd.amount)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testEachCommandWithDecimalAndComma() {
        val cmd = parser.parse(buildUpdate("/each #p1 #p2 557,52 something"))

        assertTrue(cmd is EachCommand)
        assertEquals(55752L, cmd.amount)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testSplitSinglePerson() {
        val cmd = parser.parse(buildUpdate("#person1 202"))

        assertTrue(cmd is SplitCommand)

        assertEquals(listOf("person1"), cmd.obligors)
        assertEquals(20200L, cmd.amount)
        assertEquals("", cmd.reason)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testNegativeAmount() {
        val cmd = parser.parse(buildUpdate("#person1 -202"))

        assertTrue(cmd is SplitCommand)

        assertEquals(listOf("person1"), cmd.obligors)
        assertEquals(-20200L, cmd.amount)
        assertEquals("", cmd.reason)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testSplitWithDecimal() {
        val cmd = parser.parse(buildUpdate("#person_3 557.52"))

        assertTrue(cmd is SplitCommand)
        assertEquals("tester", cmd.username)
        assertEquals(listOf("person_3"), cmd.obligors)
        assertEquals(1L, cmd.chatId)
        assertEquals(55752L, cmd.amount)
    }

    @Test
    fun testSplitMultiplePeople() {
        val cmd = parser.parse(buildUpdate("#person5 #person1 #person4 #person_3 1000 капсулы🤷‍♂"))

        assertTrue(cmd is SplitCommand)

        assertEquals(
            listOf("person5", "person1", "person4", "person_3"),
            cmd.obligors
        )
        assertEquals(100000L, cmd.amount)
        assertEquals("капсулы🤷‍♂", cmd.reason)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testSplitWithAll() {
        val cmd = parser.parse(buildUpdate("#all 189 мистер попер для полов"))

        assertTrue(cmd is SplitCommand)

        assertEquals(listOf("all"), cmd.obligors)
        assertEquals(18900L, cmd.amount)
        assertEquals("мистер попер для полов", cmd.reason)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testSplitWithReason() {
        val cmd = parser.parse(buildUpdate("#person2 140 cola"))

        assertTrue(cmd is SplitCommand)

        assertEquals(listOf("person2"), cmd.obligors)
        assertEquals(14000L, cmd.amount)
        assertEquals("cola", cmd.reason)
        assertEquals("tester", cmd.username)
        assertEquals(1L, cmd.chatId)
    }

    @Test
    fun testInvalidAmount() {
        val cmd = parser.parse(buildUpdate("#person1 abc"))

        assertNull(cmd)
    }

    @Test
    fun testNoMentions() {
        val cmd = parser.parse(buildUpdate("100 something"))
        assertNull(cmd)
    }

    @Test
    fun testEmptyMessage() {
        val update = Update()
        val cmd = parser.parse(update)

        assertNull(cmd)
    }

    @Test
    fun testUnknownSlashCommand() {
        val cmd = parser.parse(buildUpdate("/unknown"))

        assertNull(cmd)
    }

    @Test
    fun testEachWithoutMentions() {
        val cmd = parser.parse(buildUpdate("/each 100 test"))

        assertTrue(cmd is EachCommand)
        assertEquals(listOf(), cmd.obligors)
        assertEquals(10000L, cmd.amount)
        assertEquals("test", cmd.reason)
    }

    @Test
    fun testWhitespaceRobustness() {
        val cmd = parser.parse(buildUpdate("   #person1   #person2   100   test   "))

        assertTrue(cmd is SplitCommand)
        assertEquals(listOf("person1", "person2"), cmd.obligors)
        assertEquals(10000L, cmd.amount)
        assertEquals("test", cmd.reason)
    }
}
