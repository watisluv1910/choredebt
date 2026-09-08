package tk.vhhg.choredebt.web

import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.chore.ArchiveChoreService
import tk.vhhg.choredebt.service.chore.ChoreDraft
import tk.vhhg.choredebt.service.chore.CreateChoreService
import tk.vhhg.choredebt.service.chore.GetChoreCatalogService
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
 * Requires a valid session cookie (see [WebAuthInterceptor]).
 *
 */
@Controller
class ChoreSettingsPageController(
    private val getChoreCatalogService: GetChoreCatalogService,
    private val createChoreService: CreateChoreService,
    private val updateChoreService: UpdateChoreService,
    private val archiveChoreService: ArchiveChoreService,
    private val setChoreResponsibilitiesService: SetChoreResponsibilitiesService,
    private val getGroupService: GetGroupService,
    private val choreRepository: ChoreRepository,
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
     * @param model Thymeleaf model.
     *
     * @return template name `chore-settings`.
     */
    @GetMapping("/app/chores/settings")
    fun settings(
        user: WebUser,
        @RequestParam(defaultValue = "created-desc") sort: String,
        @RequestParam(defaultValue = "false") sortExpanded: Boolean,
        model: Model,
    ): String {
        fill(user, model, sort, sortExpanded)
        return "chore-settings"
    }

    /**
     * Create a chore and optionally assign selected members, then re-render settings.
     *
     * Serves `POST /app/chores/settings/create`. When `members` is
     * non-empty and creation succeeds, those members are marked responsible.
     *
     * @param user current browser user.
     * @param code chore code (stored lowercased and trimmed).
     * @param name display name.
     * @param kind schedule kind: `CONTINUOUS`, `WEEKDAY_ALIGNED`, or interval.
     * @param periodDays interval length in days; default `7`, at least `1`.
     * @param weekdays selected ISO weekdays `1..7`; default Monday.
     * @param weekday legacy single weekday parameter.
     * @param members optional person ids to mark responsible.
     * @param sort requested chore order to preserve after creation.
     * @param sortExpanded whether to keep the sorting controls expanded.
     * @param model Thymeleaf model.
     *
     * @return template name `chore-settings`.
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
        @RequestParam(required = false) members: List<Int>?,
        @RequestParam(defaultValue = "created-desc") sort: String,
        @RequestParam(defaultValue = "false") sortExpanded: Boolean,
        model: Model,
    ): String {
        val chore = createChoreService(user.personId, draft(code, name, kind, periodDays, weekdays, weekday))
        if (chore != null && !members.isNullOrEmpty()) {
            setChoreResponsibilitiesService(
                user.personId,
                chore.id,
                members.associate { PersonId(it) to true },
            )
        }
        fill(user, model, sort, sortExpanded)
        return "chore-settings"
    }

    /**
     * Update a chore and replace its responsibility set, then re-render settings.
     *
     * Serves `POST /app/chores/settings/update`. Every group member is
     * written: selected `members` become active, others inactive.
     *
     * @param user current browser user.
     * @param choreId chore to update.
     * @param code chore code (stored lowercased and trimmed).
     * @param name display name.
     * @param kind schedule kind: `CONTINUOUS`, `WEEKDAY_ALIGNED`, or interval.
     * @param periodDays interval length in days; default `7`, at least `1`.
     * @param weekdays selected ISO weekdays `1..7`; default Monday.
     * @param weekday legacy single weekday parameter.
     * @param members person ids that should remain responsible; `null` means none.
     * @param sort requested chore order to preserve after the update.
     * @param sortExpanded whether to keep the sorting controls expanded.
     * @param model Thymeleaf model.
     *
     * @return template name `chore-settings`.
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
        @RequestParam(required = false) members: List<Int>?,
        @RequestParam(defaultValue = "created-desc") sort: String,
        @RequestParam(defaultValue = "false") sortExpanded: Boolean,
        model: Model,
    ): String {
        val updated = updateChoreService(
            user.personId,
            ChoreId(choreId),
            draft(code, name, kind, periodDays, weekdays, weekday),
        )
        if (updated != null) {
            val selected = members.orEmpty().map(::PersonId).toSet()
            val all = getGroupService(user.personId).associate { it.id to (it.id in selected) }
            setChoreResponsibilitiesService(user.personId, ChoreId(choreId), all)
            model.addAttribute("settingsNotice", "updated")
        }
        fill(user, model, sort, sortExpanded)
        return "chore-settings"
    }

    /**
     * Archive a chore and re-render settings.
     *
     * Serves `POST /app/chores/settings/archive`.
     *
     * @param user current browser user.
     * @param choreId chore to archive.
     * @param sort requested chore order to preserve after archiving.
     * @param sortExpanded whether to keep the sorting controls expanded.
     * @param model Thymeleaf model.
     *
     * @return template name `chore-settings`.
     */
    @PostMapping("/app/chores/settings/archive")
    fun archive(
        user: WebUser,
        @RequestParam choreId: Long,
        @RequestParam(defaultValue = "created-desc") sort: String,
        @RequestParam(defaultValue = "false") sortExpanded: Boolean,
        model: Model,
    ): String {
        if (archiveChoreService(user.personId, ChoreId(choreId))) {
            model.addAttribute("settingsNotice", "archived")
        }
        fill(user, model, sort, sortExpanded)
        return "chore-settings"
    }

    private fun fill(user: WebUser, model: Model, sortParameter: String, sortExpanded: Boolean) {
        val catalog = getChoreCatalogService(user.personId, includeArchived = false)
        val responsibilities = catalog.associate { chore ->
            chore.id.value to choreRepository.listResponsibilities(chore.id)
                .filter { it.active }
                .map { it.personId.value }
                .toSet()
        }
        val sort = ChoreSettingsSort.parse(sortParameter)
        model.addAttribute("chores", sortChoresForSettings(catalog, responsibilities, sort))
        model.addAttribute("members", getGroupService(user.personId))
        model.addAttribute("responsibilities", responsibilities)
        model.addAttribute("sort", sort.parameter)
        model.addAttribute("sortExpanded", sortExpanded)
        model.addAttribute("nav", "/app/chores/settings")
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
     * @param periodDays interval days, coerced to at least 1.
     * @param weekdays selected ISO weekdays.
     * @param weekday legacy single ISO weekday.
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
            else -> ChoreSchedule.interval(Duration.ofDays(periodDays.coerceAtLeast(1)))
        }
        return ChoreDraft(code.lowercase().trim(), name, schedule)
    }
}
