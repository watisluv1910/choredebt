package tk.vhhg.choredebt.rest

import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.chore.PunishmentService

@RestController
class DebtController(private val punishmentService: PunishmentService) {
    @PostMapping("/punish")
    fun transact(@RequestBody request: PunishmentRequest): DebtOperation? {
        return punishmentService.invoke(
            PersonId(request.punishedOne),
            PersonId(request.other),
            request.amount,
            request.reason
        )
    }
}
