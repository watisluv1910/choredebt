package tk.vhhg.choredebt.service

import org.springframework.stereotype.Service
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.PersonRepository

@Service
class GetGroupPasswordService(
    private val personRepo: PersonRepository,
) {
    operator fun invoke(personId: PersonId): String {
        return personRepo.getGroupPassword(personId) ?: "User not found"
    }
}