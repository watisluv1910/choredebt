package tk.vhhg.choredebt.rest

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.chore.PunishmentService

@RestController
class DebtController(private val punishmentService: PunishmentService) {
    @PostMapping("/punish")
    fun transact(@RequestBody request: PunishmentRequest): DebtOperation? {

        val res = punishmentService.invoke(
            PersonId(request.punishedOne),
            PersonId(request.other),
            request.amount,
            request.reason
        )
        res?.let { return res }
        throw ResponseStatusException(HttpStatus.NOT_FOUND)
    }
}
