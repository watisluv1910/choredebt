package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.db.entity.GroupPasswordEntity
import tk.vhhg.choredebt.db.entity.PersonEntity
import tk.vhhg.choredebt.db.entity.toPerson
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository
import kotlin.jvm.optionals.getOrNull
import kotlin.random.Random

@Repository
class PersonRepositoryImpl(
    private val personJpaRepository: PersonJpaRepository,
    private val groupPasswordJpaRepository: GroupPasswordJpaRepository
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
        val pwd = groupPasswordJpaRepository.findByGroupId(GroupId(person.groupId))
        if (pwd == null) {
            val newPwd = (1..5).map { Random.nextInt('A'.code, 'Z'.code).toChar() }.joinToString("")
            groupPasswordJpaRepository.save(
                GroupPasswordEntity(
                    groupId = person.groupId,
                    password = newPwd,
                )
            )
            return newPwd
        } else {
            return pwd.password
        }
    }
}
