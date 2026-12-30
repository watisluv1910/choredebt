package tk.vhhg.choredebt.tg

import org.springframework.stereotype.Component
import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.ChoreEventId
import io.github.oshai.kotlinlogging.KotlinLogging
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.chore.CompleteChoreEventsService
import tk.vhhg.choredebt.service.chore.GetGroupChoreSettingsService
import tk.vhhg.choredebt.service.chore.GetOpenChoresService
import tk.vhhg.choredebt.service.chore.LinkTelegramIdentityService
import tk.vhhg.choredebt.service.chore.RenameChoreService
import tk.vhhg.choredebt.service.chore.SetPersonActiveForChoresService
import tk.vhhg.choredebt.service.chore.TakeChoreEventService
import tk.vhhg.choredebt.service.chore.ChoreReminderFormatter
import tk.vhhg.choredebt.service.debt.CancelDebtTransactionService
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.debt.GetHistoryService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import java.time.ZoneId

/**
 * Executes a parsed [Command] and builds a [SendMessage] reply.
 *
 * [StartCommand] and [HelpCommand] do not require a linked person.
 * `/start` with a link code calls [LinkTelegramIdentityService]
 * when `telegramUserId` is present. Every other command needs
 * [PersonIdResolver.resolve]; otherwise the reply asks the user
 * to bind Telegram with `/start КОД`.
 *
 * Chore services are optional constructor parameters so tests can omit them.
 * Debt replies are formatted by [MessageFormatter].
 *
 */
@Component
class CommandHandler(
    private val personIdResolver: PersonIdResolver,
    private val formatter: MessageFormatter,
    private val getBalance: GetBalanceService,
    private val cancelDebtTransaction: CancelDebtTransactionService,
    private val eachOwe: EachOweService,
    private val splitDebt: SplitDebtService,
    private val getHistory: GetHistoryService,
    private val getGroupService: GetGroupService,
    private val getOpenChoresService: GetOpenChoresService? = null,
    private val completeChoreEventsService: CompleteChoreEventsService? = null,
    private val takeChoreEventService: TakeChoreEventService? = null,
    private val setPersonActiveForChoresService: SetPersonActiveForChoresService? = null,
    private val renameChoreService: RenameChoreService? = null,
    private val linkTelegramIdentityService: LinkTelegramIdentityService? = null,
    private val getGroupChoreSettingsService: GetGroupChoreSettingsService? = null,
) {
    private val log = KotlinLogging.logger {}
    /**
     * Handle one command and return a reply to send, if any.
     *
     * A failed command is logged and answered with a short apology, so the
     * sender is never left without a reply.
     *
     * Notable rules:
     *
     * - [EachCommand] with empty obligors uses every group member.
     * - Obligors `listOf("all")` also mean every group member; other
     *   usernames are resolved via [PersonIdResolver.resolve], and one
     *   unknown name rejects the whole command.
     * - [TakeChoreCommand] without `eventId` lists open chores
     *   with `take_` buttons instead of taking.
     * - [CheckChoreCommand] without `eventId` returns a usage
     *   hint.
     * - [SetChoreActiveCommand] always toggles the sender, not another
     *   member.
     *
     * @param command parsed update.
     *
     * @return reply to send to `command.chatId`.
     */
    fun handleCommand(command: Command): SendMessage? {
        try {
            return handleCommandBody(command)
        } catch (error: Exception) {
            log.error(AppMarkers.TELEGRAM, error) { "tg command failed ${command::class.simpleName}" }
            return SendMessage(command.chatId.toString(), "Не удалось выполнить команду. Попробуйте позже")
        } finally {
            LogContext.clear()
        }
    }

    private fun handleCommandBody(command: Command): SendMessage? {
        log.debug(AppMarkers.TELEGRAM) { "tg command ${command::class.simpleName}" }
        if (command is StartCommand) {
            val linked = command.linkCode?.let { code ->
                val uid = command.telegramUserId ?: return@let false
                linkTelegramIdentityService?.invoke(code, uid, command.username.ifBlank { null }) != null
            }
            if (linked == false) {
                log.warn(AppMarkers.TELEGRAM) { "telegram bind failed userId=${command.telegramUserId}" }
            }
            val text = buildString {
                if (linked == true) appendLine("Telegram привязан.")
                if (linked == false) appendLine("Не удалось привязать код.")
                appendLine("/chores — список дел")
                appendLine("/check <id> — отметить дело")
                appendLine("/balance — долги")
                appendLine("/help — справка")
            }
            return SendMessage(command.chatId.toString(), text.trim())
        }
        if (command is HelpCommand) {
            return SendMessage(
                command.chatId.toString(),
                "/chores /check /take /active /inactive /rename /trash /dishes /balance /history /cancel /each",
            )
        }

        val personId = personIdResolver.resolve(command)
        if (personId == null) {
            log.warn(AppMarkers.TELEGRAM) { "unknown telegram userId=${command.telegramUserId}" }
            return SendMessage(
                command.chatId.toString(),
                "Привяжите Telegram в профиле: /start КОД",
            )
        }
        LogContext.setPerson(personId)
        val chatId = command.chatId

        return when (command) {
            is BalanceCommand -> formatter.balance(chatId, getBalance(personId))
            is CancelCommand -> formatter.cancel(chatId, cancelDebtTransaction(personId))
            is EachCommand -> {
                val transaction = resolveObligors(personId, command.obligors)
                    ?.let { eachOwe(personId, it, command.amount, command.reason) }
                if (transaction != null) formatter.each(chatId, transaction)
                else SendMessage(chatId.toString(), "Неверно указаны участники транзакции")
            }
            is SplitCommand -> {
                val transaction = resolveObligors(personId, command.obligors)
                    ?.let { splitDebt(personId, it, command.amount, command.reason) }
                if (transaction != null) formatter.split(chatId, transaction)
                else SendMessage(chatId.toString(), "Неверно указаны участники транзакции")
            }
            is HistoryCommand -> formatter.history(chatId, getHistory(personId, command.days), zoneOf(personId))
            is ListChoresCommand -> listChores(personId, chatId, checkButtons = true)
            is CheckChoreCommand -> complete(personId, chatId, command.eventId)
            is TakeChoreCommand -> take(personId, chatId, command.eventId)
            is SetChoreActiveCommand -> {
                val ok = setPersonActiveForChoresService?.invoke(personId, personId, command.active) == true
                SendMessage(
                    chatId.toString(),
                    if (ok) {
                        if (command.active) "Вам снова назначаются задания" else "Теперь вам не назначаются задания"
                    } else "Ошибка: вы не найдены среди ответственных",
                )
            }
            is RenameChoreCommand -> {
                val ok = renameChoreService?.invoke(personId, ChoreEventId(command.eventId), command.name) == true
                SendMessage(chatId.toString(), if (ok) "Переименовано" else "Ошибка: задача не найдена")
            }
            is CompleteChoreByCodeCommand -> {
                val done = completeChoreEventsService?.completeByCode(personId, command.code)
                SendMessage(
                    chatId.toString(),
                    if (done != null) "${command.code} выполнено" else "Задача не найдена",
                )
            }
            is StartCommand, is HelpCommand -> null
        }
    }

    private fun resolveObligors(personId: PersonId, mentions: List<String>): List<PersonId>? {
        if (mentions.isEmpty() || mentions == listOf("all")) {
            return getGroupService(personId).map(Person::id)
        }
        return mentions.map { personIdResolver.resolve(it) ?: return null }
    }

    private fun zoneOf(personId: PersonId): ZoneId =
        getGroupChoreSettingsService?.invoke(personId)?.zoneId ?: ZoneId.of("Europe/Moscow")

    private fun listChores(personId: PersonId, chatId: Long, checkButtons: Boolean): SendMessage {
        val items = getOpenChoresService?.invoke(personId).orEmpty()
        val text = ChoreReminderFormatter.todoMessage(items, zoneOf(personId))
            ?: "Нет дел, требующих выполнения."
        val msg = SendMessage(chatId.toString(), text)
        if (items.isNotEmpty()) {
            val prefix = if (checkButtons) "check_" else "take_"
            val label = if (checkButtons) "Сделано: " else "Взять: "
            msg.replyMarkup = InlineKeyboardMarkup(
                items.map { item ->
                    listOf(
                        InlineKeyboardButton.builder()
                            .text(label + item.chore.name)
                            .callbackData(prefix + item.event.id.value)
                            .build()
                    )
                }
            )
        }
        return msg
    }

    private fun complete(personId: PersonId, chatId: Long, eventId: Long?): SendMessage {
        if (eventId == null) {
            return SendMessage(chatId.toString(), "Использование: /check <id_события>")
        }
        val done = completeChoreEventsService?.invoke(personId, listOf(ChoreEventId(eventId)))
        val item = done?.firstOrNull()
        return if (item != null) {
            SendMessage(chatId.toString(), "Выполнено")
        } else {
            SendMessage(chatId.toString(), "Ошибка: событие не найдено")
        }
    }

    private fun take(personId: PersonId, chatId: Long, eventId: Long?): SendMessage {
        if (eventId == null) return listChores(personId, chatId, checkButtons = false)
        val taken = takeChoreEventService?.invoke(personId, ChoreEventId(eventId))
        return SendMessage(
            chatId.toString(),
            if (taken != null) "Переназначено" else "Ошибка: событие не найдено",
        )
    }
}
