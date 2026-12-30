package tk.vhhg.choredebt.db

import jakarta.persistence.EntityManager
import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.db.entity.PersonEntity
import tk.vhhg.choredebt.db.entity.toPerson
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository
import kotlin.jvm.optionals.getOrNull

/**
 * JPA implementation of [PersonRepository].
 *
 * Maps [Person] to `persons`.
 *
 */
@Repository
class PersonRepositoryImpl(
    private val personJpaRepository: PersonJpaRepository,
    private val entityManager: EntityManager,
) : PersonRepository {

    /**
     * Members of a group, ordered by id ascending.
     *
     * @param groupId group whose people are listed.
     *
     * @return mapped [Person] values.
     */
    override fun getPeopleInGroup(groupId: GroupId) =
        personJpaRepository.findByGroupIdOrderByIdAsc(groupId.value)
            .map(PersonEntity::toPerson)

    /**
     * Load one person by id.
     *
     * @param personId primary key.
     *
     * @return mapped person, or `null` if missing.
     */
    override operator fun get(personId: PersonId) =
        personJpaRepository.findById(personId.value).getOrNull()?.toPerson()

    /**
     * Insert a person without an account at the identity provider.
     *
     * @param person profile fields to store (`id` is generated).
     *
     * @return generated [PersonId].
     */
    override fun add(person: Person): PersonId {
        return personJpaRepository.save(PersonEntity(
            name = person.name,
            groupId = person.groupId.value,
            gender = person.gender.bool,
            dative = person.dative,
            username = person.username,
            choresActive = person.choresActive,
        )).id.let(::PersonId)
    }

    override fun setChoresActive(personId: PersonId, active: Boolean): Boolean {
        val person = personJpaRepository.findById(personId.value).getOrNull() ?: return false
        person.choresActive = active
        personJpaRepository.save(person)
        return true
    }

    /**
     * Store name, dative form, and gender.
     *
     * @param personId primary key.
     * @param name     `persons.name`.
     * @param dative   `persons.dative`.
     * @param gender   mapped to the nullable `persons.gender`.
     *
     * @return `false` if the person does not exist.
     */
    override fun updateProfile(personId: PersonId, name: String, dative: String, gender: Gender): Boolean {
        val person = personJpaRepository.findById(personId.value).getOrNull() ?: return false
        person.name = name
        person.dative = dative
        person.gender = gender.bool
        personJpaRepository.save(person)
        return true
    }

    /**
     * Take transaction-scoped advisory locks on the groups, always in the same order.
     *
     * @param groupIds groups whose membership changes are serialized.
     */
    override fun lockMembers(groupIds: Set<GroupId>) {
        for (groupId in groupIds.sortedBy { it.value }) {
            entityManager.createNativeQuery("SELECT 1 FROM pg_advisory_xact_lock(:namespace, :groupId)")
                .setParameter("namespace", MEMBERS_LOCK_NAMESPACE)
                .setParameter("groupId", groupId.value)
                .resultList
        }
    }

    /**
     * Change `persons.group_id`.
     *
     * @param personId primary key.
     * @param groupId  group to join.
     *
     * @return `false` if the person does not exist.
     */
    override fun moveToGroup(personId: PersonId, groupId: GroupId): Boolean {
        val person = personJpaRepository.findById(personId.value).getOrNull() ?: return false
        person.groupId = groupId.value
        personJpaRepository.save(person)
        return true
    }

    private companion object {
        const val MEMBERS_LOCK_NAMESPACE = 1_128_813_129
    }
}
