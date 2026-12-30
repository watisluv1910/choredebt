package tk.vhhg.choredebt.web

import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.service.chore.CompleteChoreEventsService
import tk.vhhg.choredebt.service.chore.GetGroupChoreSettingsService
import tk.vhhg.choredebt.service.chore.GetOpenChoresService
import tk.vhhg.choredebt.service.chore.GetPersonChoreStatusesService
import tk.vhhg.choredebt.service.chore.TakeChoreEventService

/**
 * Browser chores board: open events, completion, take-over, and active flags.
 *
 * Owns `GET /app/chores`, `GET /app/chores/fragment`,
 * `POST /app/chores/check`, and `POST /app/chores/take`.
 * Requires a valid session cookie (see [WebAuthInterceptor]).
 *
 */
@Controller
@Suppress("SpringMVCViewInspection")
class ChoresPageController(
    private val getOpenChoresService: GetOpenChoresService,
    private val getPersonChoreStatusesService: GetPersonChoreStatusesService,
    private val completeChoreEventsService: CompleteChoreEventsService,
    private val takeChoreEventService: TakeChoreEventService,
    private val getGroupChoreSettingsService: GetGroupChoreSettingsService,
) {
    /**
     * Render the chores page for the signed-in user.
     *
     * Serves `GET /app/chores` with open events and per-person statuses.
     *
     * @param user current browser user resolved by the interceptor.
     * @param model Thymeleaf model.
     *
     * @return template name `chores`.
     */
    @GetMapping("/app/chores")
    fun chores(user: WebUser, model: Model): String {
        fill(user, model)
        return "chores"
    }

    /**
     * Render the chores panel fragment for partial refresh.
     *
     * Serves `GET /app/chores/fragment`.
     *
     * @param user current browser user resolved by the interceptor.
     * @param model Thymeleaf model.
     *
     * @return fragment `fragments/chores :: panel`.
     */
    @GetMapping("/app/chores/fragment")
    fun fragment(user: WebUser, model: Model): String {
        fill(user, model)
        return "fragments/chores :: panel"
    }

    /**
     * Mark selected chore events complete and return the chores panel.
     *
     * Serves `POST /app/chores/check`. Missing `eventIds` is treated
     * as an empty list.
     *
     * @param user current browser user.
     * @param eventIds chore event ids to complete.
     * @param model Thymeleaf model.
     *
     * @return fragment `fragments/chores :: panel`.
     */
    @PostMapping("/app/chores/check")
    fun check(
        user: WebUser,
        @RequestParam(required = false) eventIds: List<Long>?,
        model: Model,
    ): String {
        completeChoreEventsService(user.personId, eventIds.orEmpty().map(::ChoreEventId))
        fill(user, model)
        return "fragments/chores :: panel"
    }

    /**
     * Take over selected chore events and return the chores panel.
     *
     * Serves `POST /app/chores/take`.
     *
     * @param user current browser user who takes the event.
     * @param eventIds selected chore event ids.
     * @param eventId legacy single chore event id.
     * @param model Thymeleaf model.
     *
     * @return fragment `fragments/chores :: panel`.
     */
    @PostMapping("/app/chores/take")
    fun take(
        user: WebUser,
        @RequestParam(required = false) eventIds: List<Long>?,
        @RequestParam(required = false) eventId: Long?,
        model: Model,
    ): String {
        takeChoreEventService(
            user.personId,
            (eventIds.orEmpty() + listOfNotNull(eventId)).distinct().map(::ChoreEventId),
        )
        fill(user, model)
        return "fragments/chores :: panel"
    }

    private fun fill(user: WebUser, model: Model) {
        model.addAttribute("items", getOpenChoresService(user.personId))
        model.addAttribute("people", getPersonChoreStatusesService(user.personId))
        model.addAttribute("zone", getGroupChoreSettingsService(user.personId)?.zoneId ?: HistoryDateTime.ZONE)
        model.addAttribute("nav", "/app/chores")
    }
}
