package tk.vhhg.choredebt.tg

/**
 * Parsed Telegram update bound to a chat and sender.
 *
 * `username` is the Telegram `userName` (no leading `@`), or empty when the
 * sender has none. `telegramUserId` identifies the sender.
 *
 * @param username Telegram username stored when the account is linked.
 * @param chatId chat to reply in.
 * @param telegramUserId numeric Telegram user id, or `null`.
 */
sealed class Command(
    val username: String,
    val chatId: Long,
    val telegramUserId: Long? = null,
)

/**
 * Split a bill among mentioned usernames.
 *
 * Produced from a non-slash message `#user ... amount` with optional reason.
 * `obligors` is `listOf("all")` when the text uses `#all`
 * (the handler then expands to the whole group). Amount is integer cents.
 *
 */
class SplitCommand(
    username: String,
    chatId: Long,
    val obligors: List<String>,
    val amount: Long,
    val reason: String,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * Charge each mentioned user the same amount (`/each`).
 *
 * Empty `obligors` means the whole group (see [CommandHandler]).
 * Amount is integer cents.
 *
 */
class EachCommand(
    username: String,
    chatId: Long,
    val obligors: List<String>,
    val amount: Long,
    val reason: String,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * Show group balances (`/balance`).
 */
class BalanceCommand(
    username: String,
    chatId: Long,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * Show recent debt operations (`/history` with optional day count).
 *
 * `days` is optional; `null` uses
 * [tk.vhhg.choredebt.service.debt.GetHistoryService]'s default window.
 *
 */
class HistoryCommand(
    username: String,
    chatId: Long,
    val days: Long? = null,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * Cancel the latest debt transaction (`/cancel`).
 */
class CancelCommand(
    username: String,
    chatId: Long,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * `/start [linkCode]` — help text, optionally consuming a Telegram link code.
 */
class StartCommand(
    username: String,
    chatId: Long,
    val linkCode: String? = null,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * `/help` — short command list. Does not require a linked identity.
 */
class HelpCommand(
    username: String,
    chatId: Long,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * `/chores` — list open chore events, with inline `check_` buttons.
 */
class ListChoresCommand(
    username: String,
    chatId: Long,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * Complete a chore event (`/check` with event id, or callback `check_` plus id).
 *
 * `eventId` is `null` when the id is missing or not a number.
 *
 */
class CheckChoreCommand(
    username: String,
    chatId: Long,
    val eventId: Long?,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * Take over a chore event (`/take` with event id, or callback `take_` plus id).
 *
 * `eventId` is `null` when the id is missing or not a number;
 * the handler then lists open chores with `take_` buttons.
 *
 */
class TakeChoreCommand(
    username: String,
    chatId: Long,
    val eventId: Long?,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * Toggle whether the sender receives chore assignments (`/active` / `/inactive`).
 */
class SetChoreActiveCommand(
    username: String,
    chatId: Long,
    val active: Boolean,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * Rename a chore event (`/rename <eventId> <name>`).
 */
class RenameChoreCommand(
    username: String,
    chatId: Long,
    val eventId: Long,
    val name: String,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)

/**
 * Complete open events by chore code (`/trash`, `/dishes`).
 */
class CompleteChoreByCodeCommand(
    username: String,
    chatId: Long,
    val code: String,
    telegramUserId: Long? = null,
) : Command(username, chatId, telegramUserId)
