package tk.vhhg.choredebt.model

/**
 * Represents one group’s daily reminder payload.
 *
 * Null or empty message fields mean that channel has nothing to send. Fields:
 *
 * - `groupChatId` – Telegram group chat, or `null` if none is configured.
 * - `groupTodo` – open chores for assignees without a personal Telegram id.
 * - `personalTodos` – todo text keyed by Telegram user id.
 * - `overdueMessage` – overdue nag text (mentions fines when group penalties are on).
 * - `inactiveMessage` – people who have chores but none active.
 * - `pushReminders` – one notification per person with open chores.
 *
 */
data class ChoreReminderBatch(
    val groupId: GroupId,
    val groupChatId: Long?,
    val groupTodo: String?,
    val personalTodos: Map<Long, String>,
    val overdueMessage: String?,
    val inactiveMessage: String?,
    val pushReminders: Map<PersonId, PushMessage> = emptyMap(),
)
