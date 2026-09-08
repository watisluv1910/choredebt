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
     * Resolve a Telegram username to a person, or throw if unknown.
     *
     * @param username Telegram `userName` without `@`.
     *
     * @return matching [PersonId].
     *
     * @throws IllegalStateException when the username is not linked.
     */
    fun resolve(username: String): PersonId =
        resolveTelegram(null, username) ?: error("unknown user $username")

    /**
     * Resolve a command sender: Telegram user id first, then username.
     *
     * @param command parsed command carrying identity fields.
     *
     * @return person id, or `null` when neither id nor username is linked.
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
