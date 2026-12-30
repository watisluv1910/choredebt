package tk.vhhg.choredebt.web

import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import tk.vhhg.choredebt.service.GetGroupPasswordService
import tk.vhhg.choredebt.service.chore.GetGroupChoreSettingsService
import tk.vhhg.choredebt.service.chore.GetPersonChoreStatusesService
import tk.vhhg.choredebt.service.chore.GroupChoreSettingsDraft
import tk.vhhg.choredebt.service.chore.IssueTelegramLinkCodeService
import tk.vhhg.choredebt.service.chore.SetPersonActiveForChoresService
import tk.vhhg.choredebt.service.chore.UpdateGroupChoreSettingsService
import java.time.Clock
import java.time.ZoneId

/**
 * Browser profile page: group code, Telegram link code, and group chore settings.
 *
 * Owns `GET /app/profile`, `POST /app/profile/telegram`,
 * `POST /app/profile/chores-active`, `POST /app/profile/penalty-enabled`,
 * and `POST /app/profile/settings`.
 * Every `POST` redirects back to the page, so a reload never repeats it.
 * Requires a valid session cookie (see [WebAuthInterceptor]).
 *
 */
@Controller
class ProfilePageController(
    private val getGroupPasswordService: GetGroupPasswordService,
    private val issueTelegramLinkCodeService: IssueTelegramLinkCodeService,
    private val getGroupChoreSettingsService: GetGroupChoreSettingsService,
    private val updateGroupChoreSettingsService: UpdateGroupChoreSettingsService,
    private val getPersonChoreStatusesService: GetPersonChoreStatusesService,
    private val setPersonActiveForChoresService: SetPersonActiveForChoresService,
    private val clock: Clock,
) {
    /**
     * Render the profile page for the signed-in user.
     *
     * Serves `GET /app/profile` with the group code, current Telegram
     * link code, and group chore settings.
     *
     * @param user current browser user resolved by the interceptor.
     * @param notice outcome of the previous form: `saved`, or `null`.
     * @param model Thymeleaf model.
     *
     * @return template name `profile`.
     */
    @GetMapping("/app/profile")
    fun profile(user: WebUser, @RequestParam(required = false) notice: String?, model: Model): String {
        model.addAttribute("profileNotice", notice)
        fill(user, model)
        return "profile"
    }

    /**
     * Issue a fresh Telegram link code and return to the profile page.
     *
     * Serves `POST /app/profile/telegram`.
     *
     * @param user current browser user.
     *
     * @return redirect to `/app/profile`.
     */
    @PostMapping("/app/profile/telegram")
    fun refreshLink(user: WebUser): String {
        issueTelegramLinkCodeService(user.personId)
        return "redirect:/app/profile"
    }

    /**
     * Save the signed-in user's chore participation preference.
     */
    @PostMapping("/app/profile/chores-active")
    fun choresActive(
        user: WebUser,
        @RequestParam active: Boolean,
    ): String {
        setPersonActiveForChoresService(user.personId, active)
        return "redirect:/app/profile"
    }

    /**
     * Save the group's automatic penalty preference.
     */
    @PostMapping("/app/profile/penalty-enabled")
    fun penaltyEnabled(
        user: WebUser,
        @RequestParam enabled: Boolean,
    ): String {
        val current = getGroupChoreSettingsService(user.personId)
        if (current != null) {
            updateGroupChoreSettingsService(
                user.personId,
                GroupChoreSettingsDraft(
                    zoneId = current.zoneId,
                    reminderHour = current.reminderHour,
                    telegramGroupChatId = current.telegramGroupChatId,
                    penaltyEnabled = enabled,
                ),
            )
        }

        return "redirect:/app/profile"
    }

    /**
     * Save group chore settings and return to the profile page.
     *
     * Serves `POST /app/profile/settings`. An invalid `timezone`
     * (`GMT±HH:MM`) keeps the current zone, and so does an unchanged offset:
     * the stored zone may have daylight-saving rules that a fixed offset
     * loses. `reminderHour` is clamped to `0..23`; blank keeps the current
     * hour. `telegramGroupChatId` is trimmed; blank clears it and a
     * non-numeric value is ignored. The independently controlled penalty
     * preference is preserved.
     *
     * @param user current browser user.
     * @param timezone typed GMT offset such as `GMT+03:00`.
     * @param reminderHour local hour when daily reminders may fire.
     * @param telegramGroupChatId optional Telegram group chat id.
     *
     * @return redirect to `/app/profile`.
     */
    @PostMapping("/app/profile/settings")
    fun settings(
        user: WebUser,
        @RequestParam timezone: String,
        @RequestParam(required = false) reminderHour: Int?,
        @RequestParam(required = false) telegramGroupChatId: String?,
    ): String {
        val current = getGroupChoreSettingsService(user.personId) ?: return "redirect:/app/profile"
        val offset = GmtOffset.parse(timezone)
        val currentOffset = current.zoneId.rules.getOffset(clock.instant())
        val chatId = telegramGroupChatId.orEmpty().trim()
        updateGroupChoreSettingsService(
            user.personId,
            GroupChoreSettingsDraft(
                zoneId = offset?.takeIf { it != currentOffset } ?: current.zoneId,
                reminderHour = reminderHour?.coerceIn(0, 23) ?: current.reminderHour,
                telegramGroupChatId = when {
                    chatId.isEmpty() -> null
                    else -> chatId.toLongOrNull() ?: current.telegramGroupChatId
                },
                penaltyEnabled = current.penaltyEnabled,
            ),
        )
        return "redirect:/app/profile?notice=saved"
    }

    private fun fill(user: WebUser, model: Model) {
        model.addAttribute("groupCode", getGroupPasswordService(user.personId))
        model.addAttribute("telegramCode", issueTelegramLinkCodeService.current(user.personId))
        val settings = getGroupChoreSettingsService(user.personId)
        model.addAttribute("settings", settings)
        model.addAttribute(
            "timezoneRaw",
            GmtOffset.format(settings?.zoneId ?: ZoneId.of("Europe/Moscow"), clock.instant()),
        )
        model.addAttribute(
            "choreActive",
            getPersonChoreStatusesService(user.personId)
                .firstOrNull { it.person.id == user.personId }
                ?.active ?: true,
        )
        model.addAttribute("nav", "/app/profile")
    }
}
