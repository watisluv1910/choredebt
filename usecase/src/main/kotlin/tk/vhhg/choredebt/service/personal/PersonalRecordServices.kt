package tk.vhhg.choredebt.service.personal

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.MoneyRules
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PersonalRecord
import tk.vhhg.choredebt.model.PersonalRecordId
import tk.vhhg.choredebt.model.PersonalRecordRules
import tk.vhhg.choredebt.model.PersonalRecordType
import tk.vhhg.choredebt.model.PersonalSummary
import tk.vhhg.choredebt.port.GroupChoreSettingsRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.PersonalRecordRepository
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Draft values for creating or updating a [PersonalRecord].
 *
 * @param type     income or expense.
 * @param amount   amount in cents, `1..`[MoneyRules.MAX_CENTS].
 * @param category label; blank becomes [PersonalRecordRules.DEFAULT_CATEGORY], longer text is cut.
 * @param note     comment; longer text is cut.
 * @param date     calendar day of the record.
 */
data class PersonalRecordDraft(
    val type: PersonalRecordType,
    val amount: Long,
    val category: String,
    val note: String,
    val date: LocalDate,
)

/**
 * One month of a person's records, ready to be shown.
 *
 * @param month      shown month.
 * @param today      current day in the group's time zone, offered for new records.
 * @param summary    totals of the month.
 * @param records    records of the month, newest first.
 * @param categories labels to suggest for each direction, own ones first.
 */
data class PersonalMonth(
    val month: YearMonth,
    val today: LocalDate,
    val summary: PersonalSummary,
    val records: List<PersonalRecord>,
    val categories: Map<PersonalRecordType, List<String>>,
)

/**
 * Application service that stores a person's income and expenses.
 *
 * Log lines carry ids only: amounts and categories are private.
 */
@Service
class SavePersonalRecordService(
    private val recordRepository: PersonalRecordRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Add a record.
     *
     * A category that differs from a known one only by letter case takes the
     * known spelling, so totals are not split.
     *
     * @param personId owner of the record.
     * @param draft    values to store.
     *
     * @return the stored record, or `null` when the amount is out of range.
     */
    @Transactional
    operator fun invoke(personId: PersonId, draft: PersonalRecordDraft): PersonalRecord? {
        val record = draft.toRecord(personId, PersonalRecordId(0)) ?: return null
        val stored = recordRepository.add(record)
        log.info(AppMarkers.PERSONAL) { "record added person=${personId.value} record=${stored.id.value}" }
        return stored
    }

    /**
     * Replace a record of the same owner.
     *
     * @param personId owner of the record.
     * @param recordId record to replace.
     * @param draft    values to store.
     *
     * @return the stored record, or `null` when the amount is out of range or the owner has no such record.
     */
    @Transactional
    operator fun invoke(personId: PersonId, recordId: PersonalRecordId, draft: PersonalRecordDraft): PersonalRecord? {
        val record = draft.toRecord(personId, recordId) ?: return null
        if (!recordRepository.update(record)) {
            log.warn(AppMarkers.PERSONAL) { "record missing person=${personId.value} record=${recordId.value}" }
            return null
        }
        log.info(AppMarkers.PERSONAL) { "record updated person=${personId.value} record=${recordId.value}" }
        return record
    }

    private fun PersonalRecordDraft.toRecord(personId: PersonId, recordId: PersonalRecordId): PersonalRecord? {
        if (amount !in 1..MoneyRules.MAX_CENTS) return null
        return PersonalRecord(
            id = recordId,
            personId = personId,
            type = type,
            amount = amount,
            category = knownSpelling(personId, type, category),
            note = note.trim().take(PersonalRecordRules.MAX_NOTE_LENGTH),
            date = date,
        )
    }

    private fun knownSpelling(personId: PersonId, type: PersonalRecordType, category: String): String {
        val typed = category.trim().take(PersonalRecordRules.MAX_CATEGORY_LENGTH).trim()
            .ifEmpty { PersonalRecordRules.DEFAULT_CATEGORY }
        val known = recordRepository.usedCategories(personId, type) + PersonalRecordRules.defaultCategories(type)
        return known.firstOrNull { it.equals(typed, ignoreCase = true) } ?: typed
    }
}

/**
 * Application service that deletes a person's record.
 */
@Service
class RemovePersonalRecordService(
    private val recordRepository: PersonalRecordRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Delete a record of its owner.
     *
     * @param personId owner of the record.
     * @param recordId record to delete.
     *
     * @return `false` when the owner has no such record.
     */
    @Transactional
    operator fun invoke(personId: PersonId, recordId: PersonalRecordId): Boolean {
        val removed = recordRepository.remove(personId, recordId)
        log.info(AppMarkers.PERSONAL) {
            "record removed person=${personId.value} record=${recordId.value} found=$removed"
        }
        return removed
    }
}

/**
 * Application service that loads one month of a person's income and expenses.
 */
@Service
class GetPersonalMonthService(
    private val recordRepository: PersonalRecordRepository,
    private val personRepository: PersonRepository,
    private val settingsRepository: GroupChoreSettingsRepository,
    private val clock: Clock,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Load records, totals, and suggested categories.
     *
     * @param personId owner of the records.
     * @param month    requested month, or `null` for the current one.
     *
     * @return the month; empty when nothing was recorded.
     */
    @Transactional(readOnly = true)
    operator fun invoke(personId: PersonId, month: YearMonth? = null): PersonalMonth {
        val zone = personRepository[personId]?.groupId?.let(settingsRepository::find)?.zoneId
            ?: ZoneId.of("Europe/Moscow")
        val today = clock.instant().atZone(zone).toLocalDate()
        val shown = month ?: YearMonth.from(today)
        val records = recordRepository.list(personId, shown.atDay(1), shown.atEndOfMonth())
        log.debug(AppMarkers.PERSONAL) { "month loaded person=${personId.value} records=${records.size}" }
        return PersonalMonth(
            month = shown,
            today = today,
            summary = recordRepository.summarize(personId, shown.atDay(1), shown.atEndOfMonth()),
            records = records,
            categories = PersonalRecordType.entries.associateWith { type ->
                (recordRepository.usedCategories(personId, type) + PersonalRecordRules.defaultCategories(type))
                    .distinct()
            },
        )
    }

    /**
     * Load one record for editing.
     *
     * @param personId owner of the record.
     * @param recordId record to load.
     *
     * @return the record, or `null` when the owner has no such record.
     */
    @Transactional(readOnly = true)
    fun find(personId: PersonId, recordId: PersonalRecordId): PersonalRecord? =
        recordRepository.find(personId, recordId)
}
