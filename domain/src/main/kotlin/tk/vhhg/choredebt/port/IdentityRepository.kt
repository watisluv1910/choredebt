package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.Identity
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId

/**
 * Persistence port that links people to accounts of the identity provider.
 *
 * Application services use this contract to find or create the person behind a
 * verified [Identity]; adapters implement it against storage.
 *
 */
interface IdentityRepository {
    /**
     * Find the person linked to an account.
     *
     * @param subject [subject][Identity.subject] of the account.
     *
     * @return linked person, or `null` if nobody has signed in with it yet.
     */
    fun findPerson(subject: String): Person?

    /**
     * Tell whether a person already has a username.
     *
     * @param username login name, compared without case.
     *
     * @return `true` for linked people and for those who have not been migrated yet.
     */
    fun existsByUsername(username: String): Boolean

    /**
     * Create a person for an account in a new group.
     *
     * Concurrent calls for one account return the same person.
     *
     * @param identity verified account.
     *
     * @return the linked person, or `null` when another person has the username.
     *         People are never taken over by name: somebody from before the
     *         provider has to be migrated first.
     */
    fun createPerson(identity: Identity): Person?

    /**
     * Follow a username that was changed at the provider.
     *
     * Does nothing when somebody else already has the username.
     *
     * @param personId person to update.
     * @param username current username of the account.
     */
    fun updateUsername(personId: PersonId, username: String)
}
