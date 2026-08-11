package tk.vhhg.choredebt.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository

@Service
class GetGroupService(private val personRepository: PersonRepository) {
    @Transactional
    operator fun invoke(personId: PersonId): List<Person> {
        val groupId = personRepository[personId]?.groupId ?: return emptyList()
        return personRepository.getPeopleInGroup(groupId)
    }
    @Transactional
    operator fun invoke(groupId: GroupId): List<Person> {
        return personRepository.getPeopleInGroup(groupId)
    }
}
