package tk.vhhg.choredebt.web

import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreEvent
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.MoneyRules
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonalRecord
import tk.vhhg.choredebt.model.PersonalRecordType
import tk.vhhg.choredebt.model.RussianDates
import tk.vhhg.choredebt.service.debt.DebtFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Display helpers for Thymeleaf views.
 */
object WebFormats {

    private val HISTORY_ZONE: ZoneId = ZoneId.of("Europe/Moscow")
    private val ADDED_AT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(HISTORY_ZONE)
    private val CHORE_ASSIGNED_DATE: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(HISTORY_ZONE)
    private val RUSSIAN: Locale = Locale.forLanguageTag("ru")
    private val MONTH_TITLE: DateTimeFormatter = DateTimeFormatter.ofPattern("LLLL yyyy", RUSSIAN)

    /**
     * Format an amount in cents as `d,dd` using the absolute value.
     *
     * The integer part is `|cents| / 100`; two fraction digits are
     * `|cents| % 100`. There is no currency symbol and no sign.
     *
     * @param cents amount in cents; negative values are shown without a minus.
     *
     * @return formatted money string such as `12,05`.
     */
    @JvmStatic
    fun money(cents: Long): String = MoneyRules.format(cents)

    /**
     * Format an amount in cents for an editable field, for example `200.00`.
     *
     * @param cents amount in cents; negative values are shown without a minus.
     *
     * @return plain decimal string.
     */
    @JvmStatic
    fun moneyInput(cents: Long): String = MoneyRules.formatInput(cents)

    /**
     * Numeric person id for form fields. [tk.vhhg.choredebt.model.PersonId] is a value class and is
     * not reliably rendered by Thymeleaf as an integer.
     *
     * @param person group member shown on a checkbox.
     *
     * @return persisted person id.
     */
    @JvmStatic
    fun personId(person: Person): Int = person.id.value

    /**
     * Numeric chore id for Thymeleaf. [tk.vhhg.choredebt.model.ChoreId]
     * is a value class and does not expose a stable Spring EL `value` property.
     */
    @JvmStatic
    fun choreId(chore: Chore): Long = chore.id.value

    /**
     * Numeric event id for Thymeleaf. The getter of a value-class property has
     * a mangled name, so Spring EL cannot read `event.id`.
     */
    @JvmStatic
    fun eventId(event: ChoreEvent): Long = event.id.value

    /**
     * Numeric record id for Thymeleaf, see [eventId].
     */
    @JvmStatic
    fun recordId(record: PersonalRecord): Long = record.id.value

    /**
     * Amount of a personal record with a sign that tells its direction.
     *
     * @param record income or expense.
     *
     * @return `+12,05` for income, `−12,05` for an expense.
     */
    @JvmStatic
    fun signedMoney(record: PersonalRecord): String =
        (if (record.type == PersonalRecordType.INCOME) "+" else "−") + money(record.amount)

    /**
     * Balance with a minus when more was spent than received.
     *
     * @param cents signed amount in cents.
     *
     * @return formatted money string.
     */
    @JvmStatic
    fun signedMoney(cents: Long): String = (if (cents < 0L) "−" else "") + money(cents)

    /** Month heading such as `Декабрь 2026`. */
    @JvmStatic
    fun monthTitle(month: YearMonth): String =
        MONTH_TITLE.format(month).replaceFirstChar { it.titlecase(RUSSIAN) }

    /** Day heading such as `5 января, понедельник`. */
    @JvmStatic
    fun dayTitle(date: LocalDate): String = RussianDates.format(date)

    /** Whether a weekday-aligned chore contains the supplied ISO weekday. */
    @JvmStatic
    fun choreHasWeekday(chore: Chore, weekday: Int): Boolean =
        chore.schedule.alignedWeekdays.any { it.value == weekday }

    /** Positive interval-days value suitable for the settings form. */
    @JvmStatic
    fun chorePeriodDays(chore: Chore): Long =
        chore.schedule.period.toDays().coerceAtLeast(1)

    /**
     * Whether `person` is on the roster of `chore`.
     *
     * Kept in Kotlin because Spring EL cannot reliably dispatch `contains`
     * against Kotlin's specialized empty-set implementation.
     */
    @JvmStatic
    fun choreHasResponsible(
        responsibilities: Map<Long, Set<Int>>,
        chore: Chore,
        person: Person,
    ): Boolean = responsibilities[chore.id.value]?.contains(person.id.value) == true

    /**
     * Whether any pairwise net is non-zero. Used by Thymeleaf instead of Spring EL
     * collection selection (`balances.?[amount != 0]`), which IntelliJ cannot parse.
     *
     * @param balances group pairwise nets.
     *
     * @return `true` when at least one row should be shown on the debts page.
     */
    @JvmStatic
    fun hasNonZeroBalances(balances: List<Balance>): Boolean =
        balances.any { it.amount != 0L }

    /**
     * Format a history timestamp in Moscow time as `dd.MM.yyyy HH:mm`.
     *
     * @param instant stored `createdAt`.
     *
     * @return local datetime string such as `01.05.2024 17:30`.
     */
    @JvmStatic
    fun addedAt(instant: Instant): String = ADDED_AT.format(instant)

    /** Format a chore assignment date in Moscow time as `dd.MM.yyyy`. */
    @JvmStatic
    fun choreAssignedDate(instant: Instant): String = CHORE_ASSIGNED_DATE.format(instant)

    /**
     * Who-owes-whom line for a pairwise net, same wording as Telegram balances.
     *
     * @param balance pairwise net in cents; `0` yields an empty string.
     *
     * @return Russian sentence such as `Боб должен Алисе 10,00`.
     */
    @JvmStatic
    fun balanceLine(balance: Balance): String = DebtFormatter.balanceLine(balance)

    /**
     * History row copy: who owed, returned, or paid into the shared fund.
     *
     * @param op one operation inside a history transaction.
     *
     * @return Russian sentence such as `Боб должен Алисе 10,00`.
     */
    @JvmStatic
    fun operationLine(op: DebtOperation): String = DebtFormatter.operationLine(op)
}
