package tk.vhhg.choredebt.web

import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import tk.vhhg.choredebt.service.chore.GetChoreLeaderboardService

/**
 * Browser chore leaderboard page.
 *
 * Owns `GET /app/leaderboard`.
 * Requires a valid session cookie (see [WebAuthInterceptor]).
 *
 */
@Controller
class LeaderboardPageController(
    private val getChoreLeaderboardService: GetChoreLeaderboardService,
) {
    /**
     * Render the chore leaderboard for the signed-in user's group.
     *
     * Serves `GET /app/leaderboard`.
     *
     * @param user current browser user resolved by the interceptor.
     * @param model Thymeleaf model.
     *
     * @return template name `leaderboard`.
     */
    @GetMapping("/app/leaderboard")
    fun leaderboard(user: WebUser, model: Model): String {
        model.addAttribute("entries", getChoreLeaderboardService(user.personId))
        model.addAttribute("nav", "/app/leaderboard")
        return "leaderboard"
    }
}
