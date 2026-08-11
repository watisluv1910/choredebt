package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository

class MockPersonRepository(
    private val groups: Map<PersonId, GroupId>
) : PersonRepository {


    override fun add(person: Person): PersonId {
        people.add(person)
        return person.id
    }

    private val people = mutableListOf<Person>()

    override fun getPeopleInGroup(groupId: GroupId): List<Person> {
        return groups.filter {
            it.value == groupId
        }.keys.toList().map { this[it] }
    }

    override fun get(personId: PersonId): Person {
        return Person(
            id = personId,
            name = "Person $personId",
            groupId = groups[personId] ?: GroupId(0)
        )
    }
}
