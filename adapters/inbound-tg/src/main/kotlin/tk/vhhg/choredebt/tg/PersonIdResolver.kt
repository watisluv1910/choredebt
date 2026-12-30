package tk.vhhg.choredebt.tg

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Component
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.TelegramIdentityRepository
import tk.vhhg.choredebt.service.chore.ResolveTelegramPersonService
import java.time.Instant

/**
 * Maps a Telegram identity to a domain [PersonId].
 *
 * Production uses [ResolveTelegramPersonService]. Tests may pass a
 * username-to-id map to the secondary constructor.
 *
 */
@Component
class PersonIdResolver @Autowired constructor(
    private val resolveTelegram: ResolveTelegramPersonService,
) {
    /**
     * Test helper: resolve usernames from a static map (Telegram user ids are unused).
     *
     * @param id map of Telegram username to numeric person id.
     */
    constructor(id: Map<String, Int>) : this(ResolveTelegramPersonService(StaticTelegramIdentity(id)))

    /**
     * Resolve a mentioned username to a person.
     *
     * @param username Telegram or app username without `@`.
     *
     * @return matching [PersonId], or `null` when nobody has this username.
     */
    fun resolve(username: String): PersonId? =
        resolveTelegram(null, username)

    /**
     * Resolve a command sender by Telegram user id.
     *
     * The username is used only by tests that build commands without an id.
     *
     * @param command parsed command carrying identity fields.
     *
     * @return person id, or `null` when the sender is not linked.
     */
    fun resolve(command: Command): PersonId? =
        resolveTelegram(command.telegramUserId, command.username)
}

private class StaticTelegramIdentity(
    private val id: Map<String, Int>,
) : TelegramIdentityRepository {
    override fun findByTelegramUserId(telegramUserId: Long): PersonId? = null
    override fun findByTelegramUsername(username: String): PersonId? = id[username]?.let(::PersonId)
    override fun findTelegramUserId(personId: PersonId): Long? = null
    override fun link(personId: PersonId, telegramUserId: Long, telegramUsername: String?) = Unit
    override fun issueLinkCode(personId: PersonId, now: Instant): String = ""
    override fun peekLinkCode(personId: PersonId, now: Instant): String? = null
    override fun consumeLinkCode(code: String, now: Instant): PersonId? = null
}
