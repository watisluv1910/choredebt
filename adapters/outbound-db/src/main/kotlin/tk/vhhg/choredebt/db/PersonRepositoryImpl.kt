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

@Repository
class PersonRepositoryImpl(
    private val personJpaRepository: PersonJpaRepository,
    private val groupPasswordRepository: GroupPasswordRepository,
) : PersonRepository {

    override fun getPeopleInGroup(groupId: GroupId) =
        personJpaRepository.findByGroupIdOrderByIdAsc(groupId.value)
            .map(PersonEntity::toPerson)

    override operator fun get(personId: PersonId) =
        personJpaRepository.findById(personId.value).getOrNull()?.toPerson()

    override fun add(person: Person, passwordHash: String): PersonId {
        return personJpaRepository.save(PersonEntity(
            name = person.name,
            groupId = person.groupId.value,
            gender = person.gender.bool,
            dative = person.dative,
            passwordHash = passwordHash,
            username = person.username
        )).id.let(::PersonId)
    }

    override fun getGroupPassword(personId: PersonId): String? {
        val person = personJpaRepository.findById(personId.value).getOrNull() ?: return null
        val groupId = GroupId(person.groupId)
        groupPasswordRepository.findByGroupId(groupId)?.let { return it }
        val newPwd = GroupCodeGenerator.generate(exclude = groupPasswordRepository.allPasswords())
        groupPasswordRepository.insert(groupId, newPwd)
        return newPwd
    }
}
