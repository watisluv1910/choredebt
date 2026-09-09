package tk.vhhg.choredebt.service

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository

/**
 * Application service that lists the members of a group.
 */
@Service
class GetGroupService(private val personRepository: PersonRepository) {

    private val log = KotlinLogging.logger {}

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
        LogContext.setGroup(groupId)
        val people = personRepository.getPeopleInGroup(groupId)
        log.debug(AppMarkers.AUTH) { "group members person=${personId.value} count=${people.size}" }
        return people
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
        LogContext.setGroup(groupId)
        val people = personRepository.getPeopleInGroup(groupId)
        log.debug(AppMarkers.AUTH) { "group members group=${groupId.value} count=${people.size}" }
        return people
    }
}
