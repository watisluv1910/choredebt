package tk.vhhg.choredebt.model

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PersonalSummaryTest {

    private val food = PersonalCategoryTotal(PersonalRecordType.EXPENSE, "Продукты", 7_500L)
    private val transport = PersonalCategoryTotal(PersonalRecordType.EXPENSE, "Транспорт", 2_500L)
    private val salary = PersonalCategoryTotal(PersonalRecordType.INCOME, "Зарплата", 8_000L)

    @Test
    fun totalsFollowTheRows() {
        val summary = PersonalSummary(listOf(salary, food, transport))
        assertEquals(8_000L, summary.income)
        assertEquals(10_000L, summary.expense)
        assertEquals(-2_000L, summary.balance)
        assertEquals(listOf(food, transport), summary.of(PersonalRecordType.EXPENSE))
    }

    @Test
    fun shareIsCountedWithinOneDirection() {
        val summary = PersonalSummary(listOf(salary, food, transport))
        assertEquals(75, summary.share(food))
        assertEquals(25, summary.share(transport))
        assertEquals(100, summary.share(salary))
        assertEquals(0, PersonalSummary(emptyList()).share(food))
    }

    @Test
    fun recordRejectsMeaninglessValues() {
        assertFailsWith<IllegalArgumentException> { record(amount = 0L) }
        assertFailsWith<IllegalArgumentException> { record(category = " ") }
        assertFailsWith<IllegalArgumentException> { record(category = "д".repeat(41)) }
    }

    private fun record(amount: Long = 1L, category: String = "Прочее") = PersonalRecord(
        id = PersonalRecordId(0),
        personId = PersonId(1),
        type = PersonalRecordType.EXPENSE,
        amount = amount,
        category = category,
        note = "",
        date = LocalDate.of(2026, 1, 5),
    )
}
