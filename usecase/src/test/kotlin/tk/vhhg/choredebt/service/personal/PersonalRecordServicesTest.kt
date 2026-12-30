package tk.vhhg.choredebt.service.personal

import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.MoneyRules
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PersonalCategoryTotal
import tk.vhhg.choredebt.model.PersonalRecord
import tk.vhhg.choredebt.model.PersonalRecordId
import tk.vhhg.choredebt.model.PersonalRecordRules
import tk.vhhg.choredebt.model.PersonalRecordType
import tk.vhhg.choredebt.model.PersonalSummary
import tk.vhhg.choredebt.port.PersonalRecordRepository
import tk.vhhg.choredebt.service.chore.MockGroupChoreSettingsRepository
import tk.vhhg.choredebt.service.debt.MockPersonRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PersonalRecordServicesTest {

    private val alice = PersonId(1)
    private val bob = PersonId(2)
    private val records = MockPersonalRecordRepository()
    private val settings = MockGroupChoreSettingsRepository()
    private val clock = Clock.fixed(Instant.parse("2026-01-31T22:30:00Z"), ZoneOffset.UTC)
    private val save = SavePersonalRecordService(records)
    private val remove = RemovePersonalRecordService(records)
    private val month = GetPersonalMonthService(
        records, MockPersonRepository(mapOf(alice to GroupId(1), bob to GroupId(1))), settings, clock,
    )

    @Test
    fun recordsAreVisibleOnlyToTheirOwner() {
        val stored = save(alice, draft())!!

        assertTrue(month(bob, YearMonth.of(2026, 1)).records.isEmpty())
        assertNull(month.find(bob, stored.id))
        assertNull(save(bob, stored.id, draft(amount = 1L)))
        assertFalse(remove(bob, stored.id))
        assertEquals(stored, month.find(alice, stored.id))
        assertTrue(remove(alice, stored.id))
    }

    @Test
    fun monthHasTotalsAndOnlyItsOwnDays() {
        save(alice, draft(amount = 10_000L, date = LocalDate.of(2026, 1, 1)))
        save(alice, draft(amount = 5_000L, date = LocalDate.of(2026, 1, 31)))
        save(alice, draft(amount = 9_000L, date = LocalDate.of(2026, 2, 1)))
        save(alice, draft(PersonalRecordType.INCOME, 50_000L, "Зарплата", date = LocalDate.of(2026, 1, 10)))

        val january = month(alice, YearMonth.of(2026, 1))

        assertEquals(3, january.records.size)
        assertEquals(15_000L, january.summary.expense)
        assertEquals(50_000L, january.summary.income)
        assertEquals(35_000L, january.summary.balance)
    }

    @Test
    fun currentMonthFollowsTheGroupTimeZone() {
        settings.save(settings.getOrCreate(GroupId(1)).copy(zoneId = ZoneId.of("Asia/Yekaterinburg")))
        assertEquals(LocalDate.of(2026, 2, 1), month(alice).today)
        assertEquals(YearMonth.of(2026, 2), month(alice).month)
    }

    @Test
    fun categoryKeepsOneSpellingAndHasDefault() {
        assertEquals("Продукты", save(alice, draft(category = " продукты "))?.category)
        assertEquals("Дача", save(alice, draft(category = "Дача"))?.category)
        assertEquals("Дача", save(alice, draft(category = "ДАЧА"))?.category)
        assertEquals(PersonalRecordRules.DEFAULT_CATEGORY, save(alice, draft(category = " "))?.category)
        assertEquals(40, save(alice, draft(category = "д".repeat(100)))?.category?.length)

        val offered = month(alice).categories.getValue(PersonalRecordType.EXPENSE)
        assertEquals(1, offered.count { it == "Продукты" })
        assertTrue(offered.indexOf("Дача") < offered.indexOf("Кафе"))
    }

    @Test
    fun amountHasToBePositiveAndBounded() {
        assertNull(save(alice, draft(amount = 0L)))
        assertNull(save(alice, draft(amount = -5L)))
        assertNull(save(alice, draft(amount = MoneyRules.MAX_CENTS + 1)))
        assertNotNull(save(alice, draft(amount = MoneyRules.MAX_CENTS)))
    }

    private fun draft(
        type: PersonalRecordType = PersonalRecordType.EXPENSE,
        amount: Long = 1_000L,
        category: String = "Продукты",
        date: LocalDate = LocalDate.of(2026, 1, 15),
    ) = PersonalRecordDraft(type, amount, category, "", date)
}

private class MockPersonalRecordRepository : PersonalRecordRepository {
    private val rows = mutableListOf<PersonalRecord>()
    private var nextId = 1L

    override fun add(record: PersonalRecord): PersonalRecord =
        record.copy(id = PersonalRecordId(nextId++)).also { rows += it }

    override fun update(record: PersonalRecord): Boolean {
        if (!remove(record.personId, record.id)) return false
        rows += record
        return true
    }

    override fun remove(personId: PersonId, recordId: PersonalRecordId) =
        rows.removeAll { it.personId == personId && it.id == recordId }

    override fun find(personId: PersonId, recordId: PersonalRecordId) =
        rows.find { it.personId == personId && it.id == recordId }

    override fun list(personId: PersonId, from: LocalDate, to: LocalDate) =
        rows.filter { it.personId == personId && it.date in from..to }.sortedByDescending { it.date }

    override fun summarize(personId: PersonId, from: LocalDate, to: LocalDate) = PersonalSummary(
        list(personId, from, to).groupBy { it.type to it.category }
            .map { (key, records) -> PersonalCategoryTotal(key.first, key.second, records.sumOf { it.amount }) },
    )

    override fun usedCategories(personId: PersonId, type: PersonalRecordType) =
        rows.filter { it.personId == personId && it.type == type }.map { it.category }.distinct()
}
