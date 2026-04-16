package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.db.entity.PersonEntity
import tk.vhhg.choredebt.db.entity.toPerson
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository
import kotlin.jvm.optionals.getOrNull

@Repository
class PersonRepositoryImpl(
    private val personJpaRepository: PersonJpaRepository
) : PersonRepository {

    override fun getPeopleInGroup(groupId: GroupId) =
        personJpaRepository.findByGroupIdOrderByIdAsc(groupId.value)
            .map(PersonEntity::toPerson)

    override operator fun get(personId: PersonId) =
        personJpaRepository.findById(personId.value).getOrNull()?.toPerson()

    override fun add(person: Person): PersonId {
        return personJpaRepository.save(PersonEntity(
            name = person.name,
            groupId = person.groupId.value,
            gender = person.gender.bool,
            dative = person.dative
        )).id.let(::PersonId)
    }

}
