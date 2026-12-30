package tk.vhhg.choredebt.tg

import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository

class MockPersonRepository(
    private val groups: Map<PersonId, GroupId>
) : PersonRepository {

    private val people = mutableListOf<Person>()

    override fun add(person: Person, passwordHash: String): PersonId {
        people.add(person)
        return person.id
    }

    override fun getGroupPassword(personId: PersonId): String? =
        throw UnsupportedOperationException("Should not be called")

    operator fun minus(personId: PersonId) {
        people.removeIf { it.id == personId }
    }

    override fun getPeopleInGroup(groupId: GroupId): List<Person> {
        return groups.filter {
            it.value == groupId
        }.keys.toList().map { get(it) }
    }

    override fun get(personId: PersonId): Person {
        return Person(
            id = personId,
            name = "Person ${personId.value}",
            groupId = groups[personId] ?: GroupId(0),
            gender = personId.deriveGender(),
            dative = "to Person ${personId.value}",
            username = "User ${personId.value}",
        )
    }
    private fun PersonId.deriveGender(): Gender {
        if (this.value % 2 == 1) return Gender.FEMALE
        return Gender.MALE
    }
}
