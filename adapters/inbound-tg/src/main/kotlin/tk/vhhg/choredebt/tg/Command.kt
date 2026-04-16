package tk.vhhg.choredebt.tg

sealed class Command(
    val username: String,
    val chatId: Long
)

class StartCommand(
    username: String,
    chatId: Long
) : Command(username, chatId)

class HelpCommand(
    username: String,
    chatId: Long
) : Command(username, chatId)

class SplitCommand(
    username: String,
    chatId: Long,
    val obligors: List<String>,
    val amount: Long,
    val reason: String,
) : Command(username, chatId)

class EachCommand(
    username: String,
    chatId: Long,
    val obligors: List<String>,
    val amount: Long,
    val reason: String,
) : Command(username, chatId)

class BalanceCommand(
    username: String,
    chatId: Long
) : Command(username, chatId)

class HistoryCommand(
    username: String,
    chatId: Long,
    val days: Long? = null,
) : Command(username, chatId)

class CancelCommand(
    username: String,
    chatId: Long
) : Command(username, chatId)
