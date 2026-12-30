package tk.vhhg.choredebt.web

import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import tk.vhhg.choredebt.model.JoinGroupResult
import tk.vhhg.choredebt.service.JoinGroupService
import tk.vhhg.choredebt.service.PreviewGroupInvitationService

/**
 * Invitation page opened from a link.
 *
 * Owns `GET /invite/{token}` and `POST /invite/{token}`. Anybody may look at an
 * invitation; accepting it requires a session (see [WebAuthInterceptor]).
 *
 */
@Controller
class InvitePageController(
    private val previewGroupInvitationService: PreviewGroupInvitationService,
    private val joinGroupService: JoinGroupService,
) {
    /**
     * Show who invites and offer to sign in or to join.
     *
     * Serves `GET /invite/{token}`. Model `inviter` is `null` when the
     * invitation is not valid.
     *
     * @param token unguessable part of the link.
     * @param error `group-not-empty` after a refused attempt.
     * @param model Thymeleaf model.
     *
     * @return template name `invite`.
     */
    @GetMapping("/invite/{token}")
    fun invite(
        @PathVariable token: String,
        @RequestParam(required = false) error: String?,
        model: Model,
    ): String {
        model.addAttribute("inviter", previewGroupInvitationService(token))
        model.addAttribute("page", "/invite/$token")
        model.addAttribute("groupNotEmpty", error == GROUP_NOT_EMPTY)
        return "invite"
    }

    /**
     * Join the group.
     *
     * Serves `POST /invite/{token}`.
     *
     * @param user current browser user.
     * @param token unguessable part of the link.
     *
     * @return redirect to `/app/debts`, or back to the invitation with the reason.
     */
    @PostMapping("/invite/{token}")
    fun join(user: WebUser, @PathVariable token: String): String = when (joinGroupService(user.personId, token)) {
        is JoinGroupResult.Joined, JoinGroupResult.AlreadyMember -> "redirect:${WebAuthSupport.HOME}"
        JoinGroupResult.GroupNotEmpty -> "redirect:/invite/$token?error=$GROUP_NOT_EMPTY"
        JoinGroupResult.InvitationInvalid -> "redirect:/invite/expired"
    }

    private companion object {
        const val GROUP_NOT_EMPTY = "group-not-empty"
    }
}
