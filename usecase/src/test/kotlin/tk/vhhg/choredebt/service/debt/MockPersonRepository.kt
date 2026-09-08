package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository

class MockPersonRepository(
    private val groups: Map<PersonId, GroupId>
) : PersonRepository {

    private val choresActive = mutableMapOf<PersonId, Boolean>()

    override fun add(person: Person, passwordHash: String): PersonId {
        people.add(person)
        return person.id
    }

    override fun getGroupPassword(personId: PersonId): String =
        throw UnsupportedOperationException("Should not be called")

    override fun setChoresActive(personId: PersonId, active: Boolean): Boolean {
        if (personId !in groups) return false
        choresActive[personId] = active
        return true
    }

    fun resetChoreParticipation() {
        choresActive.clear()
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
            groupId = groups[personId] ?: GroupId(0),
            dative = "to Person $personId",
            username = "User $personId",
            choresActive = choresActive[personId] ?: true,
        )
    }
}
