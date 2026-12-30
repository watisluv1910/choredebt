package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.toDomain
import tk.vhhg.choredebt.db.entity.toEntity
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PersonalCategoryTotal
import tk.vhhg.choredebt.model.PersonalRecord
import tk.vhhg.choredebt.model.PersonalRecordId
import tk.vhhg.choredebt.model.PersonalRecordType
import tk.vhhg.choredebt.model.PersonalSummary
import tk.vhhg.choredebt.port.PersonalRecordRepository
import java.time.LocalDate

/**
 * JPA implementation of [PersonalRecordRepository].
 *
 * Maps [PersonalRecord] to `personal_records`. Every query filters by owner.
 *
 */
@Repository
class PersonalRecordRepositoryImpl(
    private val recordJpaRepository: PersonalRecordJpaRepository,
) : PersonalRecordRepository {

    /**
     * Insert a record, forcing [PersonalRecordId] `0` so the database assigns the id.
     *
     * @param record domain record to persist (incoming id is ignored).
     *
     * @return saved record with the generated id.
     */
    override fun add(record: PersonalRecord): PersonalRecord =
        recordJpaRepository.save(record.copy(id = PersonalRecordId(0)).toEntity()).toDomain()

    /**
     * Overwrite a record if the owner has it.
     *
     * @param record domain record with an existing id.
     *
     * @return `false` when no row of this owner matches.
     */
    @Transactional
    override fun update(record: PersonalRecord): Boolean {
        recordJpaRepository.findByIdAndPersonId(record.id.value, record.personId.value) ?: return false
        recordJpaRepository.save(record.toEntity())
        return true
    }

    /**
     * Delete a record if the owner has it.
     *
     * @param personId owner.
     * @param recordId primary key.
     *
     * @return `false` when no row of this owner matches.
     */
    @Transactional
    override fun remove(personId: PersonId, recordId: PersonalRecordId): Boolean =
        recordJpaRepository.deleteByIdAndPersonId(recordId.value, personId.value) > 0

    /**
     * Load a record if the owner has it.
     *
     * @param personId owner.
     * @param recordId primary key.
     *
     * @return mapped record, or `null`.
     */
    override fun find(personId: PersonId, recordId: PersonalRecordId): PersonalRecord? =
        recordJpaRepository.findByIdAndPersonId(recordId.value, personId.value)?.toDomain()

    /**
     * Records of a period, newest first.
     *
     * @param personId owner.
     * @param from     first day, inclusive.
     * @param to       last day, inclusive.
     *
     * @return mapped records.
     */
    override fun list(personId: PersonId, from: LocalDate, to: LocalDate): List<PersonalRecord> =
        recordJpaRepository
            .findByPersonIdAndRecordDateBetweenOrderByRecordDateDescIdDesc(personId.value, from, to)
            .map { it.toDomain() }

    /**
     * Totals of a period computed in SQL.
     *
     * @param personId owner.
     * @param from     first day, inclusive.
     * @param to       last day, inclusive.
     *
     * @return one row per used direction and category.
     */
    override fun summarize(personId: PersonId, from: LocalDate, to: LocalDate): PersonalSummary =
        PersonalSummary(
            recordJpaRepository.sumByCategory(personId.value, from, to).map {
                PersonalCategoryTotal(PersonalRecordType.valueOf(it.recordType), it.category, it.amount)
            }
        )

    /**
     * Distinct categories of one direction, most frequent first.
     *
     * @param personId owner.
     * @param type     direction.
     *
     * @return labels.
     */
    override fun usedCategories(personId: PersonId, type: PersonalRecordType): List<String> =
        recordJpaRepository.findCategories(personId.value, type.name)
}
