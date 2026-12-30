package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.PersonEntity
import tk.vhhg.choredebt.db.entity.TelegramLinkCodeEntity
import tk.vhhg.choredebt.model.LinkCodeAlphabet
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.TelegramIdentityRepository
import java.security.SecureRandom
import java.time.Instant
import kotlin.jvm.optionals.getOrNull

/**
 * JPA implementation of [TelegramIdentityRepository].
 *
 * Stores Telegram ids on [PersonEntity] and short-lived link codes in
 * `telegram_link_codes`. Issued codes use [LinkCodeAlphabet.CHARS]
 * and expire after [LINK_TTL_SECONDS].
 *
 */
@Repository
class TelegramIdentityRepositoryImpl(
    private val personJpaRepository: PersonJpaRepository,
    private val linkCodeJpaRepository: TelegramLinkCodeJpaRepository,
) : TelegramIdentityRepository {
    private val random = SecureRandom()

    /**
     * Resolve a person by numeric Telegram user id.
     *
     * @param telegramUserId Telegram `user.id`.
     *
     * @return matching [PersonId], or `null`.
     */
    override fun findByTelegramUserId(telegramUserId: Long): PersonId? =
        personJpaRepository.findByTelegramUserId(telegramUserId)?.id?.let(::PersonId)

    /**
     * Resolve a person by Telegram username, then by app username.
     *
     * A leading `@` is stripped. Lookup uses `telegram_username`
     * first, then `persons.username`.
     *
     * @param username Telegram or app username, with or without `@`.
     *
     * @return matching [PersonId], or `null`.
     */
    override fun findByTelegramUsername(username: String): PersonId? {
        val normalized = username.removePrefix("@")
        return personJpaRepository.findFirstByTelegramUsernameIgnoreCaseOrderByIdDesc(normalized)?.id?.let(::PersonId)
            ?: personJpaRepository.findFirstByUsernameIgnoreCaseOrderByIdAsc(normalized)?.id?.let(::PersonId)
    }

    /**
     * Telegram user id stored on the person, if linked.
     *
     * @param personId person to inspect.
     *
     * @return Telegram id, or `null` if the person is missing or unlinked.
     */
    override fun findTelegramUserId(personId: PersonId): Long? =
        personJpaRepository.findById(personId.value).getOrNull()?.telegramUserId

    /**
     * Persist Telegram identity on an existing person.
     *
     * No-op when `personId` is unknown. A leading `@` is stripped
     * from `telegramUsername`. An account that was linked to somebody else is
     * released first: `telegram_user_id` is unique.
     *
     * @param personId          person to update.
     * @param telegramUserId    Telegram `user.id`.
     * @param telegramUsername  Telegram username, or `null`.
     */
    @Transactional
    override fun link(personId: PersonId, telegramUserId: Long, telegramUsername: String?) {
        val person = personJpaRepository.findById(personId.value).getOrNull() ?: return
        val previous = personJpaRepository.findByTelegramUserId(telegramUserId)
        if (previous != null && previous.id != person.id) {
            previous.telegramUserId = null
            previous.telegramUsername = null
            personJpaRepository.saveAndFlush(previous)
        }
        person.telegramUserId = telegramUserId
        person.telegramUsername = telegramUsername?.removePrefix("@")
        personJpaRepository.save(person)
    }

    /**
     * Replace any existing codes for the person and issue a new one.
     *
     * @param personId person the code will bind.
     * @param now      clock used to compute `expires_at`.
     *
     * @return newly stored plaintext code.
     */
    @Transactional
    override fun issueLinkCode(personId: PersonId, now: Instant): String {
        linkCodeJpaRepository.deleteByPersonId(personId.value)
        val code = generateCode()
        linkCodeJpaRepository.save(
            TelegramLinkCodeEntity(
                code = code,
                personId = personId.value,
                expiresAt = now.plusSeconds(LINK_TTL_SECONDS).epochSecond,
            )
        )
        return code
    }

    /**
     * Return a still-valid issued code without consuming it.
     *
     * @param personId person whose codes are inspected.
     * @param now      clock compared to `expires_at` (Unix seconds).
     *
     * @return first non-expired code, or `null`.
     */
    override fun peekLinkCode(personId: PersonId, now: Instant): String? =
        linkCodeJpaRepository.findByPersonId(personId.value)
            .firstOrNull { it.expiresAt > now.epochSecond }
            ?.code

    /**
     * Redeem a link code and delete the row.
     *
     * Lookup tries `code` uppercased, then the original string.
     * Expired rows are deleted and treated as unknown.
     *
     * @param code plaintext code from the user.
     * @param now  clock compared to `expires_at`.
     *
     * @return bound [PersonId], or `null` if missing or expired.
     */
    @Transactional
    override fun consumeLinkCode(code: String, now: Instant): PersonId? {
        val row = linkCodeJpaRepository.findById(code.uppercase()).getOrNull()
            ?: linkCodeJpaRepository.findById(code).getOrNull()
            ?: return null
        if (row.expiresAt <= now.epochSecond) {
            linkCodeJpaRepository.delete(row)
            return null
        }
        linkCodeJpaRepository.delete(row)
        return PersonId(row.personId)
    }

    private fun generateCode(): String = buildString(LinkCodeAlphabet.LENGTH) {
        repeat(LinkCodeAlphabet.LENGTH) {
            append(LinkCodeAlphabet.CHARS[random.nextInt(LinkCodeAlphabet.CHARS.length)])
        }
    }

    companion object {
        /** Lifetime of a newly issued Telegram link code, in seconds (`15` minutes). */
        const val LINK_TTL_SECONDS = 15 * 60L
    }
}
