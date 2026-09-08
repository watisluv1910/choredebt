package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.db.entity.PersonEntity
import tk.vhhg.choredebt.db.entity.toPerson
import tk.vhhg.choredebt.model.GroupCodeGenerator
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.GroupPasswordRepository
import tk.vhhg.choredebt.port.PersonRepository
import kotlin.jvm.optionals.getOrNull

/**
 * JPA implementation of [PersonRepository].
 *
 * Maps [Person] to `persons`. Group join codes are read (and lazily
 * created) through [GroupPasswordRepository].
 *
 */
@Repository
class PersonRepositoryImpl(
    private val personJpaRepository: PersonJpaRepository,
    private val groupPasswordRepository: GroupPasswordRepository,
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
     * Insert a person with a precomputed password hash.
     *
     * @param person       profile fields to store (`id` is generated).
     * @param passwordHash value written to `pwd_hash`.
     *
     * @return generated [PersonId].
     */
    override fun add(person: Person, passwordHash: String): PersonId {
        return personJpaRepository.save(PersonEntity(
            name = person.name,
            groupId = person.groupId.value,
            gender = person.gender.bool,
            dative = person.dative,
            passwordHash = passwordHash,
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
     * Join code for the person's group, creating one if the group has none yet.
     *
     * @param personId member whose `group_id` is used.
     *
     * @return plaintext group password, or `null` if the person does not exist.
     */
    override fun getGroupPassword(personId: PersonId): String? {
        val person = personJpaRepository.findById(personId.value).getOrNull() ?: return null
        val groupId = GroupId(person.groupId)
        groupPasswordRepository.findByGroupId(groupId)?.let { return it }
        val newPwd = GroupCodeGenerator.generate(exclude = groupPasswordRepository.allPasswords())
        groupPasswordRepository.insert(groupId, newPwd)
        return newPwd
    }
}
