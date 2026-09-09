package tk.vhhg.choredebt.web

import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.absoluteValue

/**
 * Display helpers for Thymeleaf views.
 */
object WebFormats {

    private val HISTORY_ZONE: ZoneId = ZoneId.of("Europe/Moscow")
    private val ADDED_AT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(HISTORY_ZONE)
    private val CHORE_ASSIGNED_DATE: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(HISTORY_ZONE)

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
    fun money(cents: Long): String =
        "%d,%02d".format(cents.absoluteValue / 100, cents.absoluteValue % 100)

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

    /** Whether a weekday-aligned chore contains the supplied ISO weekday. */
    @JvmStatic
    fun choreHasWeekday(chore: Chore, weekday: Int): Boolean =
        chore.schedule.alignedWeekdays.any { it.value == weekday }

    /** Positive interval-days value suitable for the settings form. */
    @JvmStatic
    fun chorePeriodDays(chore: Chore): Long =
        chore.schedule.period.toDays().coerceAtLeast(1)

    /**
     * Whether `person` is selected as an active responsible for `chore`.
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
    fun balanceLine(balance: Balance): String {
        if (balance.amount == 0L) return ""

        val debtor: Person
        val creditor: Person
        if (balance.amount > 0L) {
            debtor = balance.person2
            creditor = balance.person1
        } else {
            debtor = balance.person1
            creditor = balance.person2
        }

        return "${debtor.name} ${owesVerb(debtor)} ${creditor.dative} ${money(balance.amount)}"
    }

    /**
     * History row copy: who owed, returned, or paid into the shared fund.
     *
     * @param op one operation inside a history transaction.
     *
     * @return Russian sentence such as `Боб должен Алисе 10,00`.
     */
    @JvmStatic
    fun operationLine(op: DebtOperation): String {
        val amount = money(op.amount)

        val p1: Person
        val p2: Person
        if (isPerson1First(op)) {
            p1 = op.person1
            p2 = op.person2
        } else {
            p2 = op.person1
            p1 = op.person2
        }

        val verb = when {
            p2.gender == Gender.FEMALE && op.operationType == OperationType.CHORE -> "внесла в общий фонд"
            p2.gender == Gender.MALE && op.operationType == OperationType.CHORE -> "внёс в общий фонд"
            p2.gender == Gender.MALE && op.operationType == OperationType.DEBT -> "должен"
            p2.gender == Gender.FEMALE && op.operationType == OperationType.DEBT -> "должна"
            p2.gender == Gender.MALE && op.operationType == OperationType.RETURN -> "вернул"
            p2.gender == Gender.FEMALE && op.operationType == OperationType.RETURN -> "вернула"
            op.operationType == OperationType.RETURN -> "вернул"
            else -> "должен"
        }

        return if (op.operationType == OperationType.CHORE) {
            "${p2.name} $verb $amount"
        } else {
            "${p2.name} $verb ${p1.dative} $amount"
        }
    }

    private fun owesVerb(person: Person): String =
        if (person.gender == Gender.FEMALE) "должна" else "должен"

    private fun isPerson1First(op: DebtOperation): Boolean =
        op.amount > 0L && op.operationType in listOf(
            OperationType.CHORE,
            OperationType.DEBT,
        ) || op.amount < 0L && op.operationType == OperationType.RETURN
}
