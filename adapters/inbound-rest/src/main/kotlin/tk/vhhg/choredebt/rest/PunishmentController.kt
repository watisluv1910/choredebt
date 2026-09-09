package tk.vhhg.choredebt.rest

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.chore.PunishmentService
import io.github.oshai.kotlinlogging.KotlinLogging

/**
 * Record a chore-type debt through the legacy HTTP endpoint.
 *
 * Serves `POST /punish`. Registered only when
 * [ChoreProperties.legacyPunishHttp] (`chore.legacy-punish-http`) is `true`.
 *
 */
@RestController
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
    name = ["chore.legacy-punish-http"],
    havingValue = "true",
)
class PunishmentController(private val punishmentService: PunishmentService) {

    private val log = KotlinLogging.logger {}

    /**
     * Record a punishment between two people.
     *
     * Serves `POST /punish`. When [PunishmentService] returns `null`
     * (unknown people, different groups, zero amount, or a failed insert), the response
     * is `404 Not Found`.
     *
     * @param request punished person, counterpart, amount in cents, and reason.
     *
     * @return the created [DebtOperation].
     */
    @PostMapping("/punish")
    fun transact(@RequestBody request: PunishmentRequest): DebtOperation? {

        val res = punishmentService.invoke(
            PersonId(request.punishedOne),
            PersonId(request.other),
            request.amount,
            request.reason
        )
        res?.let { return res }
        log.warn(AppMarkers.DEBT) {
            "punish 404 punished=${request.punishedOne} other=${request.other}"
        }
        throw ResponseStatusException(HttpStatus.NOT_FOUND)
    }
}
