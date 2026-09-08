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
import kotlin.math.abs

data class TimezoneOption(
    val id: String,
    val label: String,
    val offsetSeconds: Int,
)

/**
 * Browser profile page: group code, Telegram link code, and group chore settings.
 *
 * Owns `GET /app/profile`, `POST /app/profile/telegram`,
 * `POST /app/profile/chores-active`, `POST /app/profile/penalty-enabled`,
 * and `POST /app/profile/settings`.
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
     * @param model Thymeleaf model.
     *
     * @return template name `profile`.
     */
    @GetMapping("/app/profile")
    fun profile(user: WebUser, model: Model): String {
        fill(user, model)
        return "profile"
    }

    /**
     * Issue a fresh Telegram link code and re-render the profile page.
     *
     * Serves `POST /app/profile/telegram`.
     *
     * @param user current browser user.
     * @param model Thymeleaf model.
     *
     * @return template name `profile`.
     */
    @PostMapping("/app/profile/telegram")
    fun refreshLink(user: WebUser, model: Model): String {
        issueTelegramLinkCodeService(user.personId)
        fill(user, model)
        return "profile"
    }

    /**
     * Save the signed-in user's chore participation preference.
     */
    @PostMapping("/app/profile/chores-active")
    fun choresActive(
        user: WebUser,
        @RequestParam active: Boolean,
        model: Model,
    ): String {
        setPersonActiveForChoresService(user.personId, active)
        fill(user, model)
        return "profile"
    }

    /**
     * Save the group's automatic penalty preference.
     */
    @PostMapping("/app/profile/penalty-enabled")
    fun penaltyEnabled(
        user: WebUser,
        @RequestParam enabled: Boolean,
        model: Model,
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

        fill(user, model)
        return "profile"
    }

    /**
     * Save group chore settings and re-render the profile page.
     *
     * Serves `POST /app/profile/settings`. An invalid `timezone`
     * falls back to `Europe/Moscow`. `reminderHour` is clamped to
     * `0..23`. `telegramGroupChatId` is trimmed and parsed as a
     * `Long`, or ignored when not numeric. The independently controlled
     * penalty preference is preserved.
     *
     * @param user current browser user.
     * @param timezone IANA zone id.
     * @param reminderHour local hour when daily reminders may fire.
     * @param telegramGroupChatId optional Telegram group chat id.
     * @param model Thymeleaf model.
     *
     * @return template name `profile`.
     */
    @PostMapping("/app/profile/settings")
    fun settings(
        user: WebUser,
        @RequestParam timezone: String,
        @RequestParam reminderHour: Int,
        @RequestParam(required = false) telegramGroupChatId: String?,
        model: Model,
    ): String {
        val current = getGroupChoreSettingsService(user.personId)
        val zone = runCatching { ZoneId.of(timezone) }.getOrDefault(ZoneId.of("Europe/Moscow"))
        updateGroupChoreSettingsService(
            user.personId,
            GroupChoreSettingsDraft(
                zoneId = zone,
                reminderHour = reminderHour.coerceIn(0, 23),
                telegramGroupChatId = telegramGroupChatId?.trim()?.toLongOrNull(),
                penaltyEnabled = current?.penaltyEnabled ?: false,
            ),
        )
        fill(user, model)
        return "profile"
    }

    private fun fill(user: WebUser, model: Model) {
        model.addAttribute("groupCode", getGroupPasswordService(user.personId))
        model.addAttribute("telegramCode", issueTelegramLinkCodeService.current(user.personId))
        model.addAttribute("settings", getGroupChoreSettingsService(user.personId))
        model.addAttribute("timezones", timezoneOptions())
        model.addAttribute(
            "choreActive",
            getPersonChoreStatusesService(user.personId)
                .firstOrNull { it.person.id == user.personId }
                ?.active ?: true,
        )
        model.addAttribute("nav", "/app/profile")
    }

    private fun timezoneOptions(): List<TimezoneOption> {
        val now = clock.instant()
        return ZoneId.getAvailableZoneIds()
            .map { id ->
                val offsetSeconds = ZoneId.of(id).rules.getOffset(now).totalSeconds
                TimezoneOption(
                    id = id,
                    label = "${formatGmtOffset(offsetSeconds)} — $id",
                    offsetSeconds = offsetSeconds,
                )
            }
            .sortedWith(compareBy<TimezoneOption> { it.offsetSeconds }.thenBy { it.id })
    }

    private fun formatGmtOffset(totalSeconds: Int): String {
        val absoluteMinutes = abs(totalSeconds) / 60
        val sign = if (totalSeconds >= 0) "+" else "-"
        val hours = (absoluteMinutes / 60).toString().padStart(2, '0')
        val minutes = (absoluteMinutes % 60).toString().padStart(2, '0')
        return "GMT$sign$hours:$minutes"
    }
}
