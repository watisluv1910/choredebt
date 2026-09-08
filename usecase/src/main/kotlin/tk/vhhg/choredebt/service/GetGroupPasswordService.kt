package tk.vhhg.choredebt.service

import org.springframework.stereotype.Service
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository

/**
 * Application service that returns the join code for the actor's group.
 */
@Service
class GetGroupPasswordService(
    private val personRepo: PersonRepository,
) {

    /**
     * Load the plaintext group join code for the given person.
     *
     * @param personId member whose group password is requested.
     *
     * @return the group's password, or `"User not found"` when the person or password is missing.
     */
    operator fun invoke(personId: PersonId): String {
        return personRepo.getGroupPassword(personId) ?: "User not found"
    }
}
