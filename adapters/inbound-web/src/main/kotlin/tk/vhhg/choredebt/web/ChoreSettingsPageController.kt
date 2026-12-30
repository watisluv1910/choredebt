package tk.vhhg.choredebt.web

import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreRules
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.MoneyRules
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.chore.ArchiveChoreService
import tk.vhhg.choredebt.service.chore.AssignDueChoresService
import tk.vhhg.choredebt.service.chore.ChoreDraft
import tk.vhhg.choredebt.service.chore.CreateChoreService
import tk.vhhg.choredebt.service.chore.GetChoreCatalogService
import tk.vhhg.choredebt.service.chore.GetChoreResponsiblesService
import tk.vhhg.choredebt.service.chore.SetChoreResponsibilitiesService
import tk.vhhg.choredebt.service.chore.UpdateChoreService
import java.time.DayOfWeek
import java.time.Duration

internal enum class ChoreSettingsSort(val parameter: String) {
    CREATED_DESC("created-desc"),
    CREATED_ASC("created-asc"),
    TYPE("type"),
    RESPONSIBLE_DESC("responsible-desc"),
    RESPONSIBLE_ASC("responsible-asc"),
    ;

    companion object {
        fun parse(parameter: String?): ChoreSettingsSort =
            entries.firstOrNull { it.parameter == parameter } ?: CREATED_DESC
    }
}

/** Why a chore form was rejected; `parameter` travels in the redirect query. */
internal enum class ChoreSettingsError(val parameter: String, val text: String) {
    INVALID_CODE(
        "invalid-code",
        "Код: латинские буквы, цифры, «-» и «_», первая — буква, не длиннее 32 символов",
    ),
    INVALID_NAME("invalid-name", "Укажите название не длиннее ${ChoreRules.MAX_NAME_LENGTH} символов"),
    INVALID_PENALTY("invalid-penalty", "Некорректная сумма штрафа"),
    CODE_TAKEN("code-taken", "Код уже занят другим делом"),
    ;

    companion object {
        fun parse(parameter: String?): ChoreSettingsError? =
            entries.firstOrNull { it.parameter == parameter }
    }
}

internal fun sortChoresForSettings(
    chores: List<Chore>,
    responsibilities: Map<Long, Set<Int>>,
    sort: ChoreSettingsSort,
): List<Chore> = when (sort) {
    ChoreSettingsSort.CREATED_DESC -> chores.sortedByDescending { it.id.value }
    ChoreSettingsSort.CREATED_ASC -> chores.sortedBy { it.id.value }
    ChoreSettingsSort.TYPE -> chores.sortedWith(
        compareBy<Chore> { it.schedule.kind.ordinal }.thenByDescending { it.id.value },
    )
    ChoreSettingsSort.RESPONSIBLE_DESC -> chores.sortedWith(
        compareByDescending<Chore> { responsibilities[it.id.value]?.size ?: 0 }
            .thenByDescending { it.id.value },
    )
    ChoreSettingsSort.RESPONSIBLE_ASC -> chores.sortedWith(
        compareBy<Chore> { responsibilities[it.id.value]?.size ?: 0 }
            .thenByDescending { it.id.value },
    )
}

/**
 * Browser chore catalog: create, update, archive, and assign responsibilities.
 *
 * Owns `GET /app/chores/settings`, `POST /app/chores/settings/create`,
 * `POST /app/chores/settings/update`, and `POST /app/chores/settings/archive`.
 * Every `POST` redirects back to the page, so a reload never repeats it.
 * Requires a valid session cookie (see [WebAuthInterceptor]).
 *
 */
@Controller
class ChoreSettingsPageController(
    private val getChoreCatalogService: GetChoreCatalogService,
    private val getChoreResponsiblesService: GetChoreResponsiblesService,
    private val createChoreService: CreateChoreService,
    private val updateChoreService: UpdateChoreService,
    private val archiveChoreService: ArchiveChoreService,
    private val setChoreResponsibilitiesService: SetChoreResponsibilitiesService,
    private val assignDueChoresService: AssignDueChoresService,
    private val getGroupService: GetGroupService,
) {
    /**
     * Render the chore settings page for the signed-in user's group.
     *
     * Serves `GET /app/chores/settings` with the active catalog, members,
     * and current responsibilities.
     *
     * @param user current browser user resolved by the interceptor.
     * @param sort requested chore order; defaults to newest first.
     * @param sortExpanded whether to keep the sorting controls expanded.
     * @param notice outcome of the previous form: `created`, `updated`, or `archived`.
     * @param error reason the previous form was rejected (see [ChoreSettingsError]).
     * @param model Thymeleaf model.
     *
     * @return template name `chore-settings`.
     */
    @GetMapping("/app/chores/settings")
    fun settings(
        user: WebUser,
        @RequestParam(defaultValue = "created-desc") sort: String,
        @RequestParam(defaultValue = "false") sortExpanded: Boolean,
        @RequestParam(required = false) notice: String?,
        @RequestParam(required = false) error: String?,
        model: Model,
    ): String {
        model.addAttribute("settingsNotice", notice)
        model.addAttribute("settingsError", ChoreSettingsError.parse(error)?.text)
        fill(user, model, sort, sortExpanded)
        return "chore-settings"
    }

    /**
     * Create a chore, assign selected members, and return to the settings page.
     *
     * Serves `POST /app/chores/settings/create`. When `members` is
     * non-empty and creation succeeds, those members are marked responsible
     * and the first assignment appears at once if the chore is due.
     *
     * @param user current browser user.
     * @param code chore code (stored lowercased and trimmed).
     * @param name display name.
     * @param kind schedule kind: `CONTINUOUS`, `WEEKDAY_ALIGNED`, or interval.
     * @param periodDays interval length in days; default `7`, at least `1`.
     * @param weekdays selected ISO weekdays `1..7`; default Monday.
     * @param weekday legacy single weekday parameter.
     * @param overdueAfterDays days until the chore is overdue; blank keeps the default.
     * @param penaltyEnabled whether overdue days are fined.
     * @param penaltyAmount fine per member; blank keeps the default.
     * @param members optional person ids to mark responsible.
     * @param sort requested chore order to preserve after creation.
     * @param sortExpanded whether to keep the sorting controls expanded.
     *
     * @return redirect to `/app/chores/settings`.
     */
    @PostMapping("/app/chores/settings/create")
    fun create(
        user: WebUser,
        @RequestParam code: String,
        @RequestParam name: String,
        @RequestParam kind: String,
        @RequestParam(defaultValue = "7") periodDays: Long,
        @RequestParam(required = false) weekdays: List<Int>?,
        @RequestParam(required = false) weekday: Int?,
        @RequestParam(required = false) overdueAfterDays: Int?,
        @RequestParam(defaultValue = "false") penaltyEnabled: Boolean,
        @RequestParam(required = false) penaltyAmount: String?,
        @RequestParam(required = false) members: List<Int>?,
        @RequestParam(defaultValue = "created-desc") sort: String,
        @RequestParam(defaultValue = "false") sortExpanded: Boolean,
    ): String {
        draftError(code, name, penaltyAmount)?.let { return back(sort, sortExpanded, error = it) }
        val draft = draft(
            code, name, kind, periodDays, weekdays, weekday, overdueAfterDays, penaltyEnabled, penaltyAmount,
        )
        val chore = createChoreService(user.personId, draft)
            ?: return back(sort, sortExpanded, error = ChoreSettingsError.CODE_TAKEN)
        if (!members.isNullOrEmpty()) {
            setChoreResponsibilitiesService(
                user.personId,
                chore.id,
                members.associate { PersonId(it) to true },
            )
            assignDueChoresService(chore.groupId, user.personId)
        }
        return back(sort, sortExpanded, notice = "created")
    }

    /**
     * Update a chore, replace its responsibility set, and return to the settings page.
     *
     * Serves `POST /app/chores/settings/update`. Every group member is
     * written: selected `members` become responsible, others do not.
     *
     * @param user current browser user.
     * @param choreId chore to update.
     * @param code chore code (stored lowercased and trimmed).
     * @param name display name.
     * @param kind schedule kind: `CONTINUOUS`, `WEEKDAY_ALIGNED`, or interval.
     * @param periodDays interval length in days; default `7`, at least `1`.
     * @param weekdays selected ISO weekdays `1..7`; default Monday.
     * @param weekday legacy single weekday parameter.
     * @param overdueAfterDays days until the chore is overdue; blank keeps the stored value.
     * @param penaltyEnabled whether overdue days are fined.
     * @param penaltyAmount fine per member; blank keeps the stored value.
     * @param members person ids that should remain responsible; `null` means none.
     * @param sort requested chore order to preserve after the update.
     * @param sortExpanded whether to keep the sorting controls expanded.
     *
     * @return redirect to `/app/chores/settings`.
     */
    @PostMapping("/app/chores/settings/update")
    fun update(
        user: WebUser,
        @RequestParam choreId: Long,
        @RequestParam code: String,
        @RequestParam name: String,
        @RequestParam kind: String,
        @RequestParam(defaultValue = "7") periodDays: Long,
        @RequestParam(required = false) weekdays: List<Int>?,
        @RequestParam(required = false) weekday: Int?,
        @RequestParam(required = false) overdueAfterDays: Int?,
        @RequestParam(defaultValue = "false") penaltyEnabled: Boolean,
        @RequestParam(required = false) penaltyAmount: String?,
        @RequestParam(required = false) members: List<Int>?,
        @RequestParam(defaultValue = "created-desc") sort: String,
        @RequestParam(defaultValue = "false") sortExpanded: Boolean,
    ): String {
        draftError(code, name, penaltyAmount)?.let { return back(sort, sortExpanded, error = it) }
        val updated = updateChoreService(
            user.personId,
            ChoreId(choreId),
            draft(
                code, name, kind, periodDays, weekdays, weekday, overdueAfterDays, penaltyEnabled, penaltyAmount,
            ),
        ) ?: return back(sort, sortExpanded, error = ChoreSettingsError.CODE_TAKEN)
        val selected = members.orEmpty().map(::PersonId).toSet()
        val all = getGroupService(user.personId).associate { it.id to (it.id in selected) }
        setChoreResponsibilitiesService(user.personId, updated.id, all)
        assignDueChoresService(updated.groupId, user.personId)
        return back(sort, sortExpanded, notice = "updated")
    }

    /**
     * Archive a chore and return to the settings page.
     *
     * Serves `POST /app/chores/settings/archive`.
     *
     * @param user current browser user.
     * @param choreId chore to archive.
     * @param sort requested chore order to preserve after archiving.
     * @param sortExpanded whether to keep the sorting controls expanded.
     *
     * @return redirect to `/app/chores/settings`.
     */
    @PostMapping("/app/chores/settings/archive")
    fun archive(
        user: WebUser,
        @RequestParam choreId: Long,
        @RequestParam(defaultValue = "created-desc") sort: String,
        @RequestParam(defaultValue = "false") sortExpanded: Boolean,
    ): String {
        val archived = archiveChoreService(user.personId, ChoreId(choreId))
        return back(sort, sortExpanded, notice = if (archived) "archived" else null)
    }

    private fun fill(user: WebUser, model: Model, sortParameter: String, sortExpanded: Boolean) {
        val catalog = getChoreCatalogService(user.personId, includeArchived = false)
        val responsibilities = getChoreResponsiblesService(user.personId)
            .entries.associate { (choreId, people) -> choreId.value to people.map { it.value }.toSet() }
        val sort = ChoreSettingsSort.parse(sortParameter)
        model.addAttribute("chores", sortChoresForSettings(catalog, responsibilities, sort))
        model.addAttribute("members", getGroupService(user.personId))
        model.addAttribute("responsibilities", responsibilities)
        model.addAttribute("sort", sort.parameter)
        model.addAttribute("sortExpanded", sortExpanded)
        model.addAttribute("nav", "/app/chores/settings")
    }

    private fun back(
        sort: String,
        sortExpanded: Boolean,
        notice: String? = null,
        error: ChoreSettingsError? = null,
    ): String {
        val query = listOfNotNull(
            "sort=${ChoreSettingsSort.parse(sort).parameter}",
            "sortExpanded=$sortExpanded",
            notice?.let { "notice=$it" },
            error?.let { "error=${it.parameter}" },
        )
        return "redirect:/app/chores/settings?${query.joinToString("&")}"
    }

    private fun draftError(code: String, name: String, penaltyAmount: String?): ChoreSettingsError? = when {
        !ChoreRules.isValidCode(code.lowercase().trim()) -> ChoreSettingsError.INVALID_CODE
        !ChoreRules.isValidName(name) -> ChoreSettingsError.INVALID_NAME
        !penaltyAmount.isNullOrBlank() && (MoneyRules.parse(penaltyAmount) ?: -1L) < 0L ->
            ChoreSettingsError.INVALID_PENALTY
        else -> null
    }

    /**
     * Build a [tk.vhhg.choredebt.service.chore.ChoreDraft] from form fields.
     *
     * `CONTINUOUS` ignores period and weekdays. `WEEKDAY_ALIGNED`
     * uses all valid selected weekdays (default Monday). Any other `kind` is an interval of
     * `periodDays` days. `code` is lowercased and trimmed.
     *
     * @param code raw chore code.
     * @param name display name.
     * @param kind `CONTINUOUS`, `WEEKDAY_ALIGNED`, or interval.
     * @param periodDays interval days, kept within `1..`[MAX_DAYS].
     * @param weekdays selected ISO weekdays.
     * @param weekday legacy single ISO weekday.
     * @param overdueAfterDays overdue window in days, kept within `1..`[MAX_DAYS], or `null`.
     * @param penaltyEnabled whether overdue days are fined.
     * @param penaltyAmount raw fine, already checked by [draftError].
     *
     * @return draft passed to create/update services.
     */
    private fun draft(
        code: String,
        name: String,
        kind: String,
        periodDays: Long,
        weekdays: List<Int>?,
        weekday: Int?,
        overdueAfterDays: Int?,
        penaltyEnabled: Boolean,
        penaltyAmount: String?,
    ): ChoreDraft {
        val schedule = when (kind) {
            "CONTINUOUS" -> ChoreSchedule.continuous()
            "WEEKDAY_ALIGNED" -> ChoreSchedule.weekdayAligned(
                Duration.ofDays(7),
                (weekdays.orEmpty() + listOfNotNull(weekday))
                    .filter { it in 1..7 }
                    .ifEmpty { listOf(1) }
                    .map(DayOfWeek::of)
                    .toSet(),
            )
            else -> ChoreSchedule.interval(Duration.ofDays(periodDays.coerceIn(1L, MAX_DAYS.toLong())))
        }
        return ChoreDraft(
            code = code.lowercase().trim(),
            name = name,
            schedule = schedule,
            overdueAfterDays = overdueAfterDays?.coerceIn(1, MAX_DAYS),
            penaltyEnabled = penaltyEnabled,
            penaltyAmountCents = penaltyAmount?.let(MoneyRules::parse),
        )
    }

    companion object {
        /** Longest period and overdue window accepted by the form, in days. */
        const val MAX_DAYS = 3650
    }
}
