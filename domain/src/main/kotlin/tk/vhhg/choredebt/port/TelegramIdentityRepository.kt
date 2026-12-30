package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.PersonId
import java.time.Instant

/**
 * Persistence port for linking people to Telegram identities.
 *
 * Application services use this contract to resolve Telegram users, issue
 * one-time link codes, and store the resulting link; adapters implement it
 * against storage.
 *
 */
interface TelegramIdentityRepository {
    /**
     * Find the person linked to a Telegram user id.
     *
     * @param telegramUserId Telegram numeric user id.
     *
     * @return linked [PersonId], or `null` if none.
     */
    fun findByTelegramUserId(telegramUserId: Long): PersonId?

    /**
     * Find the person linked to a Telegram username.
     *
     * @param username Telegram username to look up.
     *
     * @return linked [PersonId], or `null` if none.
     */
    fun findByTelegramUsername(username: String): PersonId?

    /**
     * Find the Telegram user id linked to a person.
     *
     * @param personId person whose Telegram id is requested.
     *
     * @return Telegram user id, or `null` if the person is unlinked.
     */
    fun findTelegramUserId(personId: PersonId): Long?

    /**
     * Store a Telegram identity on a person.
     *
     * An account that was linked to somebody else moves to `personId`.
     *
     * @param personId          person to link.
     * @param telegramUserId    Telegram numeric user id.
     * @param telegramUsername  Telegram username, or `null` if unknown.
     */
    fun link(personId: PersonId, telegramUserId: Long, telegramUsername: String?)

    /**
     * Issue a new one-time link code for a person, replacing any previous code.
     *
     * @param personId person who will present the code in Telegram.
     * @param now      current time used to stamp expiry.
     *
     * @return the newly issued code.
     */
    fun issueLinkCode(personId: PersonId, now: Instant): String

    /**
     * Return a still-valid link code for a person without consuming it.
     *
     * @param personId person whose code is requested.
     * @param now      current time used to reject expired codes.
     *
     * @return a valid unused code, or `null` if none.
     */
    fun peekLinkCode(personId: PersonId, now: Instant): String?

    /**
     * Consume a one-time link code.
     *
     * A successful consume invalidates the code so it cannot be reused.
     *
     * @param code code presented by the Telegram user.
     * @param now  current time used to reject expired codes.
     *
     * @return [PersonId] that issued the code, or `null` if the
     *         code is unknown or expired.
     */
    fun consumeLinkCode(code: String, now: Instant): PersonId?
}
