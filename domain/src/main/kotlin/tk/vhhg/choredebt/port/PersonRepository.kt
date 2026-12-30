package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId

/**
 * Persistence port for people in a group.
 *
 * Application services use this contract to load members and change their
 * membership; adapters implement it against storage.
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
     * Persist a new person.
     *
     * @param person person to insert; adapters assign the id.
     *
     * @return assigned [PersonId].
     */
    fun add(person: Person): PersonId

    /**
     * Persist whether a person may receive chore assignments.
     *
     * @return `true` when the person exists and was updated.
     */
    fun setChoresActive(personId: PersonId, active: Boolean): Boolean = false

    /**
     * Persist how a person is called.
     *
     * @param personId person to update.
     * @param name     display name.
     * @param dative   Russian dative form of the name.
     * @param gender   grammatical gender.
     *
     * @return `true` when the person exists and was updated.
     */
    fun updateProfile(personId: PersonId, name: String, dative: String, gender: Gender): Boolean = false

    /**
     * Serialize people who join or leave the given groups.
     *
     * The lock is held until the current transaction ends. Implementations
     * without concurrent writers may ignore it.
     *
     * @param groupIds groups whose members are about to change.
     */
    fun lockMembers(groupIds: Set<GroupId>) = Unit

    /**
     * Move a person to another group.
     *
     * @param personId person to move.
     * @param groupId  group to join.
     *
     * @return `true` when the person exists and was moved.
     */
    fun moveToGroup(personId: PersonId, groupId: GroupId): Boolean = false
}
