package tk.vhhg.choredebt.service

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.Identity
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.port.IdentityRepository

/**
 * Application service that finds or creates the person behind an identity-provider account.
 */
@Service
class SignInService(
    private val identityRepository: IdentityRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Resolve a verified account to a person.
     *
     * The first sign-in creates a person in a group of their own. Later ones
     * follow a username changed at the provider.
     *
     * @param identity account proven by the provider's token.
     *
     * @return the linked person, or `null` when another person has the username,
     *         for example one that has not been migrated to the provider yet.
     */
    @Transactional
    operator fun invoke(identity: Identity): Person? {
        val known = identityRepository.findPerson(identity.subject)
        if (known != null) {
            LogContext.setPerson(known.id)
            if (known.username != identity.username) {
                identityRepository.updateUsername(known.id, identity.username)
                log.info(AppMarkers.AUTH) { "username followed person=${known.id.value}" }
            }
            return known
        }

        val created = identityRepository.createPerson(identity)
        if (created == null) {
            log.warn(AppMarkers.AUTH) { "sign-in rejected: username belongs to another person" }
            return null
        }
        LogContext.setPerson(created.id)
        log.info(AppMarkers.AUTH) { "person created person=${created.id.value} group=${created.groupId.value}" }
        return created
    }
}
