package tk.vhhg.choredebt.tg

import org.springframework.stereotype.Component
import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.Transaction
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.debt.*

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
) {

    fun handleCommand(command: Command): SendMessage? {
        val personId = personIdResolver.resolve(command.username)
        val chatId = command.chatId

        return when (command) {

            is StartCommand -> null
            is HelpCommand -> null

            is BalanceCommand -> {
                val data = getBalance(personId)
                formatter.balance(chatId, data)
            }

            is CancelCommand -> {
                val tx = cancelDebtTransaction(personId)
                formatter.cancel(chatId, tx)
            }

            is EachCommand -> {
                val obligors = if (command.obligors.isEmpty()) {
                    getGroupService(personId).map(Person::id)
                } else {
                    command.obligors.map(personIdResolver::resolve)
                }
                val transaction: Transaction? = eachOwe(
                    personId,
                    obligors,
                    command.amount,
                    command.reason
                )
                if (transaction != null) {
                    formatter.each(chatId, transaction)
                } else {
                    SendMessage(
                        chatId.toString(),
                        "Неверно указаны участники транзакции"
                    )
                }
            }

            is SplitCommand -> {
                val obligors = if (command.obligors == listOf("all")) {
                    getGroupService(personId).map { it.id }
                } else {
                    command.obligors.map(personIdResolver::resolve)
                }
                val transaction = splitDebt(
                    personId,
                    obligors,
                    command.amount,
                    command.reason
                )
                if (transaction != null) {
                    formatter.split(chatId, transaction)
                } else {
                    SendMessage(
                        chatId.toString(),
                        "Неверно указаны участники транзакции"
                    )
                }
            }

            is HistoryCommand -> {
                val data = getHistory(personId, command.days)
                formatter.history(chatId, data)
            }
        }
    }
}
