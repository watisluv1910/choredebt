package tk.vhhg.choredebt.tg

import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.chore.PunishmentService
import tk.vhhg.choredebt.service.debt.CancelDebtTransactionService
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.debt.GetHistoryService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.telegram.telegrambots.meta.api.methods.ParseMode
import tk.vhhg.choredebt.log.AppMarkers
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommandHandlingTests {

    private val log = KotlinLogging.logger {}

    private val groups = mutableMapOf<PersonId, GroupId>()
    private val personRepo = MockPersonRepository(groups)
    private val repo = MockDebtRepository(groups, personRepo)

    private val cancelDebt = CancelDebtTransactionService(repo, personRepo)
    private val eachOweService = EachOweService(repo, personRepo)
    private val getBalanceService = GetBalanceService(repo, personRepo)
    private val getHistoryService = GetHistoryService(repo, personRepo, 3)
    private val splitService = SplitDebtService(eachOweService)
    private val getGroupService = GetGroupService(personRepo)

    private val personIdResolver = PersonIdResolver(mutableMapOf(
        "1" to 1,
        "2" to 2,
        "3" to 3,
        "4" to 4,
        "5" to 5
    ))
    private val commandHandler = CommandHandler(
        personIdResolver,
        MessageFormatter(),
        getBalanceService,
        cancelDebt,
        eachOweService,
        splitService,
        getHistoryService,
        getGroupService
    )
    @BeforeTest
    fun setUp() {
        groups.clear()
        repo.clear()
    }

    @Test
    fun testSplitCommand() {
        1 group 1
        2 group 1
        3 group 1

        var sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2"), 5000, "test"))
        log.debug(AppMarkers.TELEGRAM) { sm?.text }
        assertEquals(
            """Разделено `50,00` между 1 участниками \(по `50,00` каждый\):
Person 2 должен to Person 1 `50,00` \(test\)""",
            sm?.text
        )
        sm = commandHandler.handleCommand(CancelCommand("1", 1))
        log.debug(AppMarkers.TELEGRAM) { sm?.text }
        assertEquals(
            """Отменена последняя операция:

Person 2 должен to Person 1 `50,00` \(test\)

Удалено записей: 1
""", sm?.text
        )

    }

    @Test
    fun testNegativeAmounts() {
        1 group 1
        2 group 1
        3 group 1

        var sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2"), 5000, "test"))
        assertEquals(
            """Разделено `50,00` между 1 участниками \(по `50,00` каждый\):
Person 2 должен to Person 1 `50,00` \(test\)""",
            sm?.text
        )

        sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2"), -5000, "test"))
        log.debug(AppMarkers.TELEGRAM) { sm?.text }
        assertEquals(
            """Разделено `50,00` между 1 участниками \(по `50,00` каждый\):
Person 2 вернул to Person 1 `50,00` \(test\)""",
            sm?.text
        )
    }

    @Test
    fun testNegativeAmountsWithLargerPriorDebt() {
        1 group 1
        2 group 1
        3 group 1

        var sm = commandHandler.handleCommand(SplitCommand("2", 1, listOf("1"), 6000, "test"))
        assertEquals(
            """Разделено `60,00` между 1 участниками \(по `60,00` каждый\):
Person 1 должна to Person 2 `60,00` \(test\)""",
            sm?.text
        )

        sm = commandHandler.handleCommand(SplitCommand("2", 1, listOf("1"), -5000, "test"))
        log.debug(AppMarkers.TELEGRAM) { sm?.text }
        assertEquals(
            """Разделено `50,00` между 1 участниками \(по `50,00` каждый\):
Person 1 вернула to Person 2 `50,00` \(test\)""",
            sm?.text
        )
    }

    @Test
    fun testReturnDebtReversed() {
        1 group 1
        2 group 1
        3 group 1


        var sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2"), 6000, ""))
        assertEquals("""Разделено `60,00` между 1 участниками \(по `60,00` каждый\):
Person 2 должен to Person 1 `60,00`""", sm?.text)

        sm = commandHandler.handleCommand(SplitCommand("2", 1, listOf("1"), 5000, ""))
        assertEquals("""Разделено `50,00` между 1 участниками \(по `50,00` каждый\):
Person 2 вернул to Person 1 `50,00`""", sm?.text)
    }

    @Test
    fun testSplitService() {
        1 group 1
        2 group 1
        3 group 1

        val sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2", "3", "1"), 5000, ""))
        log.debug(AppMarkers.TELEGRAM) { sm?.text }
        assertEquals("""Разделено `50,00` между 3 участниками \(по `16,67` каждый\):
Person 2 должен to Person 1 `16,67`
Person 3 должна to Person 1 `16,67`""", sm?.text)
    }

    @Test
    fun testEachOweService() {
        1 group 1
        2 group 1
        3 group 1

        val sm = commandHandler.handleCommand(EachCommand("1", 1, listOf("2", "3", "1"), 10000, ""))
        log.debug(AppMarkers.TELEGRAM) { sm?.text }
        assertEquals("""Разделено `300,00` между 3 пользователями \(по `100,00` каждый\):
Person 2 должен to Person 1 `100,00`
Person 3 должна to Person 1 `100,00`""", sm?.text)
    }

    @Test
    fun testSingleSplit() {
        1 group 1
        2 group 1
        3 group 1

        val sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2"), 5000, ""))
        log.debug(AppMarkers.TELEGRAM) { sm?.text }
        assertEquals("""Разделено `50,00` между 1 участниками \(по `50,00` каждый\):
Person 2 должен to Person 1 `50,00`""", sm?.text)
    }

    @Test
    fun testAllCommand() {
        1 group 1
        2 group 1
        3 group 1

        val sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("all"), 3000, ""))
        assertEquals("""Разделено `30,00` между 3 участниками \(по `10,00` каждый\):
Person 2 должен to Person 1 `10,00`
Person 3 должна to Person 1 `10,00`""", sm?.text)
    }

    @Test
    fun testEachAllCommand() {
        1 group 1
        2 group 1
        3 group 1

        val sm = commandHandler.handleCommand(EachCommand("1", 1, listOf(), 3000, ""))
        assertEquals("""Разделено `90,00` между 3 пользователями \(по `30,00` каждый\):
Person 2 должен to Person 1 `30,00`
Person 3 должна to Person 1 `30,00`""", sm?.text)
    }

    @Test
    fun testSelfSplit() {
        1 group 1
        2 group 1
        3 group 1

        val sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("1"), 5000, ""))
        log.debug(AppMarkers.TELEGRAM) { sm?.text }
        assertEquals("""Нет операций""", sm?.text)
    }

    @Test
    fun testSingleEach() {
        1 group 1
        2 group 1
        3 group 1

        val sm = commandHandler.handleCommand(EachCommand("1", 1, listOf("2"), 10000, ""))
        assertEquals("""Разделено `100,00` между 1 пользователями \(по `100,00` каждый\):
Person 2 должен to Person 1 `100,00`""", sm?.text)
    }

    @Test
    fun testSingleReturn() {
        1 group 1
        2 group 1
        3 group 1

        var sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2"), 5000, ""))
        assertEquals("""Разделено `50,00` между 1 участниками \(по `50,00` каждый\):
Person 2 должен to Person 1 `50,00`""", sm?.text)

        sm = commandHandler.handleCommand(SplitCommand("2", 1, listOf("1"), 5000, ""))
        assertEquals("""Разделено `50,00` между 1 участниками \(по `50,00` каждый\):
Person 2 вернул to Person 1 `50,00`""", sm?.text)
    }

    @Test
    fun testReturnDebt() {
        1 group 1
        2 group 1
        3 group 1


        var sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2"), 5000, ""))
        assertEquals("""Разделено `50,00` между 1 участниками \(по `50,00` каждый\):
Person 2 должен to Person 1 `50,00`""", sm?.text)

        sm = commandHandler.handleCommand(SplitCommand("2", 1, listOf("1"), 6000, ""))
        assertEquals("""Разделено `60,00` между 1 участниками \(по `60,00` каждый\):
Person 2 вернул to Person 1 `50,00` и теперь Person 1 должна to Person 2 `10,00`""", sm?.text)
    }

    @Test
    fun testBalancePrintsNoDebts() {
        1 group 1
        2 group 1
        3 group 1

        val sm = commandHandler.handleCommand(BalanceCommand("1", 1))
        assertEquals("""Долгов нет""", sm?.text)
    }

    @Test
    fun testHistory() {
        1 group 1
        2 group 1
        3 group 1


        commandHandler.handleCommand(SplitCommand("1", 1, listOf("2"), 5000, ""))

        commandHandler.handleCommand(SplitCommand("2", 1, listOf("1"), 6000, ""))

        val sm = commandHandler.handleCommand(HistoryCommand("1", 1))
        assertEquals("""История операций:

Person 2 должен to Person 1 `50,00`
Person 2 вернул to Person 1 `50,00`
Person 1 должна to Person 2 `10,00`""",
            sm?.text?.replace(Regex("""\\\[.*] """), "")
        )
    }

    @Test
    fun testChoreHistory() {
        1 group 1
        2 group 1
        3 group 1


        PunishmentService(repo, personRepo).invoke(PersonId(2), PersonId(1), 3, "4")
        PunishmentService(repo, personRepo).invoke(PersonId(2), PersonId(3), 3, "4")
        PunishmentService(repo, personRepo).invoke(PersonId(1), PersonId(3), 3, "4")

        val sm = commandHandler.handleCommand(HistoryCommand("1", 1))
        assertEquals("""История операций:

Person 2 внёс в общий фонд `0,03` \(4\)
Person 2 внёс в общий фонд `0,03` \(4\)
Person 1 внесла в общий фонд `0,03` \(4\)""",
            sm?.text?.replace(Regex("""\\\[.*] """), "")
        )
    }

    @Test
    fun testDifferentGroups() {
        1 group 1
        2 group 1
        3 group 1
        4 group 2
        5 group 2
        6 group 2

        var sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2", "3", "1"), 5000, ""))
        assertEquals("""Разделено `50,00` между 3 участниками \(по `16,67` каждый\):
Person 2 должен to Person 1 `16,67`
Person 3 должна to Person 1 `16,67`""", sm?.text)

        sm = commandHandler.handleCommand(HistoryCommand("4", 2))
        assertEquals("История пуста", sm?.text)

        sm = commandHandler.handleCommand(BalanceCommand("4", 2))
        assertEquals("Долгов нет", sm?.text)
    }

    @Test
    fun testOrderInBalance() {
        1 group 1
        2 group 1
        3 group 1

        var sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2", "3", "1"), 5000, ""))
        assertEquals("""Разделено `50,00` между 3 участниками \(по `16,67` каждый\):
Person 2 должен to Person 1 `16,67`
Person 3 должна to Person 1 `16,67`""", sm?.text)

        sm = commandHandler.handleCommand(BalanceCommand("2", 1))
        assertEquals("""Долги в этом чате:

Person 2 должен to Person 1 `16,67`
Person 3 должна to Person 1 `16,67`""", sm?.text)
        sm = commandHandler.handleCommand(BalanceCommand("3", 1))
        assertEquals("""Долги в этом чате:

Person 3 должна to Person 1 `16,67`
Person 2 должен to Person 1 `16,67`""", sm?.text)

    }

    @Test
    fun unknownMentionIsAnsweredInsteadOfIgnored() {
        1 group 1
        2 group 1

        val sm = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2", "nobody"), 5000, ""))
        assertEquals("Неверно указаны участники транзакции", sm?.text)
        assertEquals("Долгов нет", commandHandler.handleCommand(BalanceCommand("1", 1))?.text)
    }

    @Test
    fun eachUnderstandsAllMention() {
        1 group 1
        2 group 1

        val sm = commandHandler.handleCommand(EachCommand("1", 1, listOf("all"), 3000, ""))
        assertEquals("Разделено `60,00` между 2 пользователями \\(по `30,00` каждый\\):\n" +
            "Person 2 должен to Person 1 `30,00`", sm?.text)
    }

    @Test
    fun usernameAloneDoesNotIdentifySender() {
        1 group 1
        val sm = commandHandler.handleCommand(BalanceCommand("1", 1, telegramUserId = 777L))
        assertEquals("Привяжите Telegram в профиле: /start КОД", sm?.text)
    }

    @Test
    fun onlyRepliesWithMarkupAskForMarkdown() {
        1 group 1
        2 group 1

        assertNull(commandHandler.handleCommand(BalanceCommand("1", 1))?.parseMode)
        val split = commandHandler.handleCommand(SplitCommand("1", 1, listOf("2"), 5000, ""))
        assertEquals(ParseMode.MARKDOWNV2, split?.parseMode)
        assertEquals(ParseMode.MARKDOWNV2, commandHandler.handleCommand(BalanceCommand("1", 1))?.parseMode)
        assertEquals(ParseMode.MARKDOWNV2, commandHandler.handleCommand(HistoryCommand("1", 1))?.parseMode)
        assertEquals(ParseMode.MARKDOWNV2, commandHandler.handleCommand(CancelCommand("1", 1))?.parseMode)
    }

    @Test
    fun unlinkedUserMustBindTelegram() {
        val sm = commandHandler.handleCommand(BalanceCommand("nobody", 1))
        assertEquals("Привяжите Telegram в профиле: /start КОД", sm?.text)
    }

    @Test
    fun startReturnsChoreAndDebtHelp() {
        val sm = commandHandler.handleCommand(StartCommand("1", 1))
        assertNotNull(sm)
        assertTrue(sm.text.contains("/chores"))
        assertTrue(sm.text.contains("/balance"))
    }

    @Test
    fun choreCommandsWithoutCatalogStaySafe() {
        1 group 1
        assertEquals(
            "Нет дел, требующих выполнения.",
            commandHandler.handleCommand(ListChoresCommand("1", 1))?.text,
        )
        assertEquals(
            "Ошибка: событие не найдено",
            commandHandler.handleCommand(CheckChoreCommand("1", 1, 1))?.text,
        )
        assertEquals(
            "Ошибка: событие не найдено",
            commandHandler.handleCommand(TakeChoreCommand("1", 1, 1))?.text,
        )
        assertEquals(
            "Ошибка: вы не найдены среди ответственных",
            commandHandler.handleCommand(SetChoreActiveCommand("1", 1, false))?.text,
        )
        assertEquals(
            "Ошибка: задача не найдена",
            commandHandler.handleCommand(RenameChoreCommand("1", 1, 1, "Кухня"))?.text,
        )
        assertEquals(
            "Задача не найдена",
            commandHandler.handleCommand(CompleteChoreByCodeCommand("1", 1, "trash"))?.text,
        )
    }

    private infix fun Int.group(g: Int) { groups[PersonId(this)] = GroupId(g) }
}
