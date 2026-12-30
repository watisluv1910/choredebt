package tk.vhhg.choredebt.web

import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import tk.vhhg.choredebt.model.MoneyRules
import tk.vhhg.choredebt.model.PersonalRecord
import tk.vhhg.choredebt.model.PersonalRecordId
import tk.vhhg.choredebt.model.PersonalRecordType
import tk.vhhg.choredebt.service.personal.GetPersonalMonthService
import tk.vhhg.choredebt.service.personal.PersonalRecordDraft
import tk.vhhg.choredebt.service.personal.RemovePersonalRecordService
import tk.vhhg.choredebt.service.personal.SavePersonalRecordService
import java.time.DateTimeException
import java.time.LocalDate
import java.time.YearMonth

/** Records of one day, titled for the list. */
data class PersonalDay(val title: String, val records: List<PersonalRecord>)

/**
 * Browser page with the signed-in person's own income and expenses.
 *
 * Owns `GET /app/personal`, `POST /app/personal`, and
 * `POST /app/personal/remove`. Records are visible only to their owner.
 * Requires a valid session cookie (see [WebAuthInterceptor]).
 *
 */
@Controller
class PersonalPageController(
    private val getPersonalMonthService: GetPersonalMonthService,
    private val savePersonalRecordService: SavePersonalRecordService,
    private val removePersonalRecordService: RemovePersonalRecordService,
) {
    /**
     * Render one month of records with totals and the form.
     *
     * Serves `GET /app/personal`.
     *
     * @param user current browser user resolved by the interceptor.
     * @param month `yyyy-MM`; anything else shows the current month.
     * @param edit id of the record to load into the form.
     * @param type direction selected in an empty form.
     * @param model Thymeleaf model.
     *
     * @return template name `personal`.
     */
    @GetMapping("/app/personal")
    fun personal(
        user: WebUser,
        @RequestParam(required = false) month: String?,
        @RequestParam(required = false) edit: Long?,
        @RequestParam(required = false) type: String?,
        model: Model,
    ): String {
        val form = edit?.let { getPersonalMonthService.find(user.personId, PersonalRecordId(it)) }?.let(PersonalForm::of)
        fill(user, model, parseMonth(month), form, parseType(type))
        return "personal"
    }

    /**
     * Add a record, or replace the one with the given `id`.
     *
     * Serves `POST /app/personal`. On success redirects to the month of the
     * record. Rejected input is shown again with model `personalError`.
     *
     * @param user current browser user.
     * @param id record to replace, or `null` to add one.
     * @param type [PersonalRecordType] constant; anything else means an expense.
     * @param amount decimal amount, optionally a `+`-sum of parts.
     * @param category free-text label; blank becomes the default one.
     * @param note optional comment.
     * @param date ISO date.
     * @param model Thymeleaf model.
     *
     * @return redirect to `/app/personal`, or template `personal` with the error.
     */
    @PostMapping("/app/personal")
    fun save(
        user: WebUser,
        @RequestParam(required = false) id: Long?,
        @RequestParam(required = false) type: String?,
        @RequestParam amount: String,
        @RequestParam(required = false) category: String?,
        @RequestParam(required = false) note: String?,
        @RequestParam date: String,
        model: Model,
    ): String {
        val form = PersonalForm(id, parseType(type), amount, category.orEmpty(), note.orEmpty(), date)
        val cents = MoneyRules.parse(amount)
        val day = parseDate(date)
        val error = when {
            cents == null || cents <= 0L -> "Сумма должна быть больше нуля"
            day == null -> "Некорректная дата"
            else -> {
                val draft = PersonalRecordDraft(form.type, cents, form.category, form.note, day)
                val saved = if (id == null) {
                    savePersonalRecordService(user.personId, draft)
                } else {
                    savePersonalRecordService(user.personId, PersonalRecordId(id), draft)
                }
                if (saved == null) "Запись не найдена: возможно, её уже удалили" else null
            }
        }
        if (error == null) return "redirect:/app/personal?month=${YearMonth.from(day)}&type=${form.type}"

        model.addAttribute("personalError", error)
        fill(user, model, day?.let(YearMonth::from), form, form.type)
        return "personal"
    }

    /**
     * Delete a record.
     *
     * Serves `POST /app/personal/remove`.
     *
     * @param user current browser user.
     * @param id record to delete.
     * @param month month to return to.
     *
     * @return redirect to `/app/personal`.
     */
    @PostMapping("/app/personal/remove")
    fun remove(
        user: WebUser,
        @RequestParam id: Long,
        @RequestParam(required = false) month: String?,
    ): String {
        removePersonalRecordService(user.personId, PersonalRecordId(id))
        return "redirect:/app/personal" + parseMonth(month)?.let { "?month=$it" }.orEmpty()
    }

    private fun fill(user: WebUser, model: Model, month: YearMonth?, form: PersonalForm?, type: PersonalRecordType) {
        val shown = getPersonalMonthService(user.personId, month)
        val day = if (YearMonth.from(shown.today) == shown.month) shown.today else shown.month.atDay(1)
        model.addAttribute("month", shown.month.toString())
        model.addAttribute("monthTitle", WebFormats.monthTitle(shown.month))
        model.addAttribute("previousMonth", shown.month.minusMonths(1).toString())
        model.addAttribute("nextMonth", shown.month.plusMonths(1).toString())
        model.addAttribute("summary", shown.summary)
        model.addAttribute("expenses", shown.summary.of(PersonalRecordType.EXPENSE))
        model.addAttribute("incomes", shown.summary.of(PersonalRecordType.INCOME))
        model.addAttribute(
            "days",
            shown.records.groupBy { it.date }.map { (date, records) -> PersonalDay(WebFormats.dayTitle(date), records) },
        )
        model.addAttribute("expenseCategories", shown.categories.getValue(PersonalRecordType.EXPENSE))
        model.addAttribute("incomeCategories", shown.categories.getValue(PersonalRecordType.INCOME))
        model.addAttribute("form", form ?: PersonalForm.blank(type, day))
        model.addAttribute("nav", "/app/personal")
    }

    private fun parseType(type: String?): PersonalRecordType =
        PersonalRecordType.entries.firstOrNull { it.name == type } ?: PersonalRecordType.EXPENSE

    private fun parseMonth(month: String?): YearMonth? = parse(month, YearMonth::parse)?.takeIf { it.year in YEARS }

    private fun parseDate(date: String): LocalDate? = parse(date, LocalDate::parse)?.takeIf { it.year in YEARS }

    private fun <T> parse(value: String?, parser: (String) -> T): T? = try {
        value?.let(parser)
    } catch (_: DateTimeException) {
        null
    }

    private companion object {
        val YEARS = 2000..2100
    }
}
