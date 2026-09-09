package tk.vhhg.choredebt.service

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository

/**
 * Application service that returns the join code for the actor's group.
 */
@Service
class GetGroupPasswordService(
    private val personRepo: PersonRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Load the plaintext group join code for the given person.
     *
     * @param personId member whose group password is requested.
     *
     * @return the group's password, or `"User not found"` when the person or password is missing.
     */
    operator fun invoke(personId: PersonId): String {
        val password = personRepo.getGroupPassword(personId)
        if (password == null) {
            log.warn(AppMarkers.AUTH) { "group password missing person=${personId.value}" }
            return "User not found"
        }
        log.debug(AppMarkers.AUTH) { "group password loaded person=${personId.value}" }
        return password
    }
}
