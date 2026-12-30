package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PersonalCategoryTotal
import tk.vhhg.choredebt.model.PersonalRecord
import tk.vhhg.choredebt.model.PersonalRecordId
import tk.vhhg.choredebt.model.PersonalRecordType
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.PersonalRecordRepository
import tk.vhhg.choredebt.testsupport.PostgresDataJpaTest
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Import(PersonalRecordRepositoryImpl::class, PersonRepositoryImpl::class)
@Suppress("SpringJavaInjectionPointsAutowiringInspection")
class PersonalRecordRepositoryTest(
    @Autowired val recordRepo: PersonalRecordRepository,
    @Autowired val personRepo: PersonRepository,
) : PostgresDataJpaTest() {

    @Test
    fun ownerStoresChangesAndRemovesRecord() {
        val ann = person("ann")
        val bob = person("bob")
        val stored = recordRepo.add(record(ann, 1_250L, "Кафе", "2026-01-05"))
        val changed = stored.copy(amount = 990L, note = "обед")

        assertFalse(recordRepo.update(changed.copy(personId = bob)))
        assertTrue(recordRepo.update(changed))
        assertEquals(changed, recordRepo.find(ann, stored.id))
        assertNull(recordRepo.find(bob, stored.id))
        assertFalse(recordRepo.remove(bob, stored.id))
        assertTrue(recordRepo.remove(ann, stored.id))
        assertNull(recordRepo.find(ann, stored.id))
    }

    @Test
    fun periodIsInclusiveNewestFirstAndSummedByCategory() {
        val ann = person("ann")
        recordRepo.add(record(ann, 100L, "Кафе", "2025-12-31"))
        val first = recordRepo.add(record(ann, 200L, "Кафе", "2026-01-01"))
        val middle = recordRepo.add(record(ann, 700L, "Продукты", "2026-01-15"))
        val last = recordRepo.add(record(ann, 300L, "Кафе", "2026-01-31"))
        val salary = recordRepo.add(record(ann, 5_000L, "Зарплата", "2026-01-31", PersonalRecordType.INCOME))
        recordRepo.add(record(person("bob"), 9_999L, "Кафе", "2026-01-15"))
        val from = LocalDate.parse("2026-01-01")
        val to = LocalDate.parse("2026-01-31")

        assertEquals(listOf(salary, last, middle, first), recordRepo.list(ann, from, to))
        val summary = recordRepo.summarize(ann, from, to)
        assertEquals(
            listOf(
                PersonalCategoryTotal(PersonalRecordType.INCOME, "Зарплата", 5_000L),
                PersonalCategoryTotal(PersonalRecordType.EXPENSE, "Продукты", 700L),
                PersonalCategoryTotal(PersonalRecordType.EXPENSE, "Кафе", 500L),
            ),
            summary.categories,
        )
        assertEquals(3_800L, summary.balance)
        assertEquals(listOf("Кафе", "Продукты"), recordRepo.usedCategories(ann, PersonalRecordType.EXPENSE))
    }

    private fun record(
        personId: PersonId,
        amount: Long,
        category: String,
        date: String,
        type: PersonalRecordType = PersonalRecordType.EXPENSE,
    ) = PersonalRecord(PersonalRecordId(0), personId, type, amount, category, "", LocalDate.parse(date))

    private fun person(name: String): PersonId = personRepo.add(
        Person(PersonId(0), name, GroupId(1), dative = name, username = name),
    )
}
