package tk.vhhg.choredebt.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository

/**
 * Application service that lists the members of a group.
 */
@Service
class GetGroupService(private val personRepository: PersonRepository) {

    /**
     * List every person in the actor's group.
     *
     * @param personId member whose group should be listed.
     *
     * @return group members, or an empty list if the person has no group.
     */
    @Transactional
    operator fun invoke(personId: PersonId): List<Person> {
        val groupId = personRepository[personId]?.groupId ?: return emptyList()
        return personRepository.getPeopleInGroup(groupId)
    }

    /**
     * List every person in the given group.
     *
     * @param groupId group whose members should be listed.
     *
     * @return people currently in that group.
     */
    @Transactional
    operator fun invoke(groupId: GroupId): List<Person> {
        return personRepository.getPeopleInGroup(groupId)
    }
}
