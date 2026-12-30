package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PersonalRecord
import tk.vhhg.choredebt.model.PersonalRecordId
import tk.vhhg.choredebt.model.PersonalRecordType
import tk.vhhg.choredebt.model.PersonalSummary
import java.time.LocalDate

/**
 * Persistence port for [PersonalRecord]s.
 *
 * Every read and write names the owner, so a record id taken from somebody
 * else's page finds nothing. Adapters implement the port against storage.
 *
 */
interface PersonalRecordRepository {
    /**
     * Persist a new record.
     *
     * @param record record to insert; adapters assign its [id][PersonalRecord.id].
     *
     * @return stored record with its assigned id.
     */
    fun add(record: PersonalRecord): PersonalRecord

    /**
     * Persist changes to an existing record.
     *
     * @param record record to store, including its id and owner.
     *
     * @return `false` when the owner has no such record.
     */
    fun update(record: PersonalRecord): Boolean

    /**
     * Delete one record.
     *
     * @param personId owner of the record.
     * @param recordId record to delete.
     *
     * @return `false` when the owner has no such record.
     */
    fun remove(personId: PersonId, recordId: PersonalRecordId): Boolean

    /**
     * Load one record.
     *
     * @param personId owner of the record.
     * @param recordId record to load.
     *
     * @return the record, or `null` when the owner has no such record.
     */
    fun find(personId: PersonId, recordId: PersonalRecordId): PersonalRecord?

    /**
     * List records of a period, newest first.
     *
     * @param personId owner of the records.
     * @param from     first day, inclusive.
     * @param to       last day, inclusive.
     *
     * @return matching records.
     */
    fun list(personId: PersonId, from: LocalDate, to: LocalDate): List<PersonalRecord>

    /**
     * Sum records of a period by direction and category.
     *
     * @param personId owner of the records.
     * @param from     first day, inclusive.
     * @param to       last day, inclusive.
     *
     * @return totals of the period.
     */
    fun summarize(personId: PersonId, from: LocalDate, to: LocalDate): PersonalSummary

    /**
     * List categories a person has used, most frequent first.
     *
     * @param personId owner of the records.
     * @param type     direction of the records.
     *
     * @return distinct categories.
     */
    fun usedCategories(personId: PersonId, type: PersonalRecordType): List<String>
}
