package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId

interface PersonRepository {

    fun getPeopleInGroup(groupId: GroupId): List<Person>

    operator fun get(personId: PersonId): Person?

    fun add(person: Person, passwordHash: String): PersonId

    fun getGroupPassword(personId: PersonId): String?

}
