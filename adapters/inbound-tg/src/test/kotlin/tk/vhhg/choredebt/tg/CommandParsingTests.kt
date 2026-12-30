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
    fun testSenderWithoutUsernameIsKept() {
        val update = buildUpdate("/balance")
        update.message.from = User().apply { id = 42L }

        val cmd = parser.parse(update)

        assertTrue(cmd is BalanceCommand)
        assertEquals("", cmd.username)
        assertEquals(42L, cmd.telegramUserId)
    }

    @Test
    fun testAmountThatOverflowsIsIgnored() {
        assertNull(parser.parse(buildUpdate("#person1 99999999999999999999")))
        assertNull(parser.parse(buildUpdate("#person1 1e30")))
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

    @Test
    fun testChoresCommand() {
        val cmd = parser.parse(buildUpdate("/chores"))
        assertTrue(cmd is ListChoresCommand)
    }

    @Test
    fun testCheckCommand() {
        val cmd = parser.parse(buildUpdate("/check 12"))
        assertTrue(cmd is CheckChoreCommand)
        assertEquals(12L, cmd.eventId)
    }

    @Test
    fun testStartWithLinkCode() {
        val cmd = parser.parse(buildUpdate("/start ABCDEF"))
        assertTrue(cmd is StartCommand)
        assertEquals("ABCDEF", cmd.linkCode)
    }

    @Test
    fun testTakeCommand() {
        val cmd = parser.parse(buildUpdate("/take 9"))
        assertTrue(cmd is TakeChoreCommand)
        assertEquals(9L, cmd.eventId)
    }

    @Test
    fun testActiveAndInactiveCommands() {
        val active = parser.parse(buildUpdate("/active"))
        assertTrue(active is SetChoreActiveCommand && active.active)
        val inactive = parser.parse(buildUpdate("/inactive"))
        assertTrue(inactive is SetChoreActiveCommand && !inactive.active)
    }

    @Test
    fun testRenameAndAliasCommands() {
        val rename = parser.parse(buildUpdate("/rename 4 Кухня"))
        assertTrue(rename is RenameChoreCommand)
        assertEquals(4L, rename.eventId)
        assertEquals("Кухня", rename.name)
        val trash = parser.parse(buildUpdate("/trash"))
        assertTrue(trash is CompleteChoreByCodeCommand && trash.code == "trash")
        val dishes = parser.parse(buildUpdate("/dishes"))
        assertTrue(dishes is CompleteChoreByCodeCommand && dishes.code == "dishes")
    }

    @Test
    fun testChoreCallbacks() {
        val check = parser.parse(callbackUpdate("check_12"))
        assertTrue(check is CheckChoreCommand)
        assertEquals(12L, check.eventId)
        val take = parser.parse(callbackUpdate("take_8"))
        assertTrue(take is TakeChoreCommand)
        assertEquals(8L, take.eventId)
    }

    private fun callbackUpdate(data: String): Update {
        val update = Update()
        val query = org.telegram.telegrambots.meta.api.objects.CallbackQuery()
        query.data = data
        query.from = User().apply { userName = "tester"; id = 42L }
        query.message = Message().apply { chat = Chat().apply { id = 1L } }
        update.callbackQuery = query
        return update
    }
}
