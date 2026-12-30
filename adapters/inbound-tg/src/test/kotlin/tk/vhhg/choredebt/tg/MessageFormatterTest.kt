package tk.vhhg.choredebt.tg

import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MessageFormatterTest {

    private val formatter = MessageFormatter()
    private val anna = Person(PersonId(1), "anna_k.", GroupId(1), dative = "anna_k.", username = "anna_k.")
    private val jean = Person(PersonId(2), "Жан-Поль", GroupId(1), dative = "Жану-Полю", username = "jean")

    @Test
    fun balanceEscapesNames() {
        assertEquals(
            """
            Долги в этом чате:

            Жан\-Поль должен anna\_k\. `10,00`
            """.trimIndent(),
            formatter.balance(1, listOf(Balance(anna, jean, 1000L))).text,
        )
    }

    @Test
    fun historyUsesGroupTimeZone() {
        val op = DebtOperation(
            id = 1L,
            person1 = anna,
            person2 = jean,
            amount = 1000L,
            createdAt = Instant.parse("2026-05-01T22:30:00Z"),
            groupId = GroupId(1),
            operationType = OperationType.DEBT,
            transactionId = 1L,
            reason = "такси",
        )
        assertEquals(
            """
            История операций:

            \[02\.05\.2026 01:30\] Жан\-Поль должен anna\_k\. `10,00` \(такси\)
            """.trimIndent(),
            formatter.history(1, listOf(op), ZoneOffset.ofHours(3)).text,
        )
    }

    @Test
    fun shortReplyIsSentAsIs() {
        val message = SendMessage("1", "коротко")
        assertSame(message, message.splitByLength().single())
    }

    @Test
    fun longReplyIsSplitBetweenLines() {
        val lines = (1..600).map { "строка номер $it" }
        val message = SendMessage("1", lines.joinToString("\n")).apply {
            parseMode = "MarkdownV2"
            replyMarkup = InlineKeyboardMarkup()
        }

        val parts = message.splitByLength()

        assertTrue(parts.size > 1)
        assertTrue(parts.all { it.text.length <= MAX_MESSAGE_LENGTH })
        assertTrue(parts.all { it.parseMode == "MarkdownV2" && it.chatId == "1" })
        assertEquals(lines, parts.flatMap { it.text.lines() })
        assertNull(parts.first().replyMarkup)
        assertSame(message.replyMarkup, parts.last().replyMarkup)
    }
}
