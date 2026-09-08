package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId

/**
 * Persistence port for people in a group.
 *
 * Application services use this contract to load members and group join codes;
 * adapters implement it against storage.
 *
 */
interface PersonRepository {

    /**
     * List members of a group.
     *
     * @param groupId group whose members are requested.
     *
     * @return people in the group.
     */
    fun getPeopleInGroup(groupId: GroupId): List<Person>

    /**
     * Load one person by id.
     *
     * @param personId person to load.
     *
     * @return the person, or `null` if it does not exist.
     */
    operator fun get(personId: PersonId): Person?

    /**
     * Persist a new person with the given password hash.
     *
     * @param person       person to insert; adapters assign the id.
     * @param passwordHash stored password hash (already hashed).
     *
     * @return assigned [PersonId].
     */
    fun add(person: Person, passwordHash: String): PersonId

    /**
     * Persist whether a person may receive chore assignments.
     *
     * @return `true` when the person exists and was updated.
     */
    fun setChoresActive(personId: PersonId, active: Boolean): Boolean = false

    /**
     * Load the group password (join code) for `personId`'s group.
     *
     * @param personId member whose group's code is requested.
     *
     * @return plaintext group password, or `null` if the person is unknown.
     */
    fun getGroupPassword(personId: PersonId): String?
}
