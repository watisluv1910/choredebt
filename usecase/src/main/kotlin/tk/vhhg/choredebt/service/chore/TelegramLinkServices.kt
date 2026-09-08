package tk.vhhg.choredebt.service.chore

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.TelegramIdentityRepository
import java.time.Clock
import java.time.Instant

/**
 * Application service that issues Telegram account-link codes for a person.
 */
@Service
class IssueTelegramLinkCodeService(
    private val telegramIdentityRepository: TelegramIdentityRepository,
    private val clock: Clock,
) {
    /**
     * Issue a new link code for `personId`, replacing any previous code.
     *
     * @param personId person who will later redeem the code from Telegram.
     *
     * @return the newly issued plaintext code.
     */
    @Transactional
    operator fun invoke(personId: PersonId): String {
        return telegramIdentityRepository.issueLinkCode(personId, clock.instant())
    }

    /**
     * Return a still-valid link code, issuing one when none is peekable.
     *
     * @param personId person whose current code is requested.
     *
     * @return an existing unexpired code, or a newly issued one.
     */
    @Transactional
    fun current(personId: PersonId): String? =
        telegramIdentityRepository.peekLinkCode(personId, clock.instant())
            ?: telegramIdentityRepository.issueLinkCode(personId, clock.instant())
}

/**
 * Application service that binds a Telegram identity to a person by consuming a link code.
 */
@Service
class LinkTelegramIdentityService(
    private val telegramIdentityRepository: TelegramIdentityRepository,
    private val clock: Clock,
) {
    /**
     * Consume `code` and link the Telegram user to that person.
     *
     * @param code             one-time link code.
     * @param telegramUserId   Telegram numeric user id to store.
     * @param telegramUsername optional Telegram username to store.
     * @param now              instant used when consuming the code; defaults to the clock.
     *
     * @return the linked [PersonId], or `null` if the code is missing or expired.
     */
    @Transactional
    operator fun invoke(
        code: String,
        telegramUserId: Long,
        telegramUsername: String?,
        now: Instant = clock.instant(),
    ): PersonId? {
        val personId = telegramIdentityRepository.consumeLinkCode(code, now) ?: return null
        telegramIdentityRepository.link(personId, telegramUserId, telegramUsername)
        return personId
    }
}

/**
 * Application service that resolves a [PersonId] from Telegram identity fields.
 */
@Service
class ResolveTelegramPersonService(
    private val telegramIdentityRepository: TelegramIdentityRepository,
) {
    /**
     * Resolve a person by Telegram user id, falling back to username.
     *
     * A non-null `telegramUserId` is tried first. Username lookup strips a leading
     * `@` and ignores blank values.
     *
     * @param telegramUserId   Telegram numeric user id, if known.
     * @param telegramUsername Telegram username, with or without `@`.
     *
     * @return the matching person, or `null` if neither identity is linked.
     */
    operator fun invoke(telegramUserId: Long?, telegramUsername: String?): PersonId? {
        if (telegramUserId != null) {
            telegramIdentityRepository.findByTelegramUserId(telegramUserId)?.let { return it }
        }

        val username = telegramUsername?.removePrefix("@")?.takeIf { it.isNotBlank() } ?: return null
        return telegramIdentityRepository.findByTelegramUsername(username)
    }
}
