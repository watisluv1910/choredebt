package tk.vhhg.choredebt.service.chore

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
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

    private val log = KotlinLogging.logger {}

    /**
     * Issue a new link code for `personId`, replacing any previous code.
     *
     * @param personId person who will later redeem the code from Telegram.
     *
     * @return the newly issued plaintext code.
     */
    @Transactional
    operator fun invoke(personId: PersonId): String {
        LogContext.setPerson(personId)
        val code = telegramIdentityRepository.issueLinkCode(personId, clock.instant())
        log.info(AppMarkers.TELEGRAM) { "telegram link code issued person=${personId.value}" }
        return code
    }

    /**
     * Return a still-valid link code, issuing one when none is peekable.
     *
     * @param personId person whose current code is requested.
     *
     * @return an existing unexpired code, or a newly issued one.
     */
    @Transactional
    fun current(personId: PersonId): String? {
        LogContext.setPerson(personId)
        val existing = telegramIdentityRepository.peekLinkCode(personId, clock.instant())
        if (existing != null) {
            log.debug(AppMarkers.TELEGRAM) { "telegram link code peeked person=${personId.value}" }
            return existing
        }
        val issued = telegramIdentityRepository.issueLinkCode(personId, clock.instant())
        log.info(AppMarkers.TELEGRAM) { "telegram link code issued person=${personId.value}" }
        return issued
    }
}

/**
 * Application service that tells whether a person has linked a Telegram account.
 */
@Service
class GetTelegramLinkStatusService(
    private val telegramIdentityRepository: TelegramIdentityRepository,
) {

    /**
     * Check the stored Telegram identity.
     *
     * @param personId person whose link is checked.
     *
     * @return `true` when reminders can reach the person in Telegram.
     */
    @Transactional
    operator fun invoke(personId: PersonId): Boolean =
        telegramIdentityRepository.findTelegramUserId(personId) != null
}

/**
 * Application service that binds a Telegram identity to a person by consuming a link code.
 */
@Service
class LinkTelegramIdentityService(
    private val telegramIdentityRepository: TelegramIdentityRepository,
    private val clock: Clock,
) {

    private val log = KotlinLogging.logger {}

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
        val personId = telegramIdentityRepository.consumeLinkCode(code, now) ?: run {
            log.warn(AppMarkers.TELEGRAM) { "telegram link code rejected telegramUser=$telegramUserId" }
            return null
        }
        telegramIdentityRepository.link(personId, telegramUserId, telegramUsername)
        LogContext.setPerson(personId)
        log.info(AppMarkers.TELEGRAM) {
            "telegram identity linked person=${personId.value} telegramUser=$telegramUserId"
        }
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

    private val log = KotlinLogging.logger {}

    /**
     * Resolve a person by Telegram user id, or by username when no id is known.
     *
     * A non-null `telegramUserId` decides alone: a username can be released and claimed by
     * somebody else, so it never identifies a sender. Username lookup serves mentions; it
     * strips a leading `@` and ignores blank values.
     *
     * @param telegramUserId   Telegram numeric user id, if known.
     * @param telegramUsername Telegram username, with or without `@`.
     *
     * @return the matching person, or `null` if the identity is not linked.
     */
    operator fun invoke(telegramUserId: Long?, telegramUsername: String?): PersonId? {
        if (telegramUserId != null) {
            val personId = telegramIdentityRepository.findByTelegramUserId(telegramUserId)
            log.debug(AppMarkers.TELEGRAM) { "resolved telegram user=$telegramUserId person=${personId?.value}" }
            return personId
        }

        val username = telegramUsername?.removePrefix("@")?.takeIf { it.isNotBlank() } ?: return null
        val personId = telegramIdentityRepository.findByTelegramUsername(username)
        log.debug(AppMarkers.TELEGRAM) { "resolved telegram username person=${personId?.value}" }
        return personId
    }
}
