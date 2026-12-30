package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import tk.vhhg.choredebt.db.entity.PersonalRecordEntity
import java.time.LocalDate

/**
 * Spring Data repository for [PersonalRecordEntity] (`personal_records`).
 */
interface PersonalRecordJpaRepository : JpaRepository<PersonalRecordEntity, Long> {
    /**
     * One record of one owner.
     *
     * @param id       primary key.
     * @param personId owner.
     *
     * @return matching row, or `null`.
     */
    fun findByIdAndPersonId(id: Long, personId: Int): PersonalRecordEntity?

    /**
     * Delete one record of one owner.
     *
     * @param id       primary key.
     * @param personId owner.
     *
     * @return number of rows deleted.
     */
    fun deleteByIdAndPersonId(id: Long, personId: Int): Long

    /**
     * Records of a period, newest first.
     *
     * @param personId owner.
     * @param from     first day, inclusive.
     * @param to       last day, inclusive.
     *
     * @return rows ordered by day then id, both descending.
     */
    fun findByPersonIdAndRecordDateBetweenOrderByRecordDateDescIdDesc(
        personId: Int,
        from: LocalDate,
        to: LocalDate,
    ): List<PersonalRecordEntity>

    /**
     * Sums of a period by direction and category.
     *
     * @param personId owner.
     * @param from     first day, inclusive.
     * @param to       last day, inclusive.
     *
     * @return one [PersonalTotalRow] per used pair, largest first.
     */
    @Query(
        """
        SELECT r.recordType AS recordType, r.category AS category, SUM(r.amount) AS amount
        FROM PersonalRecordEntity r
        WHERE r.personId = :personId AND r.recordDate BETWEEN :from AND :to
        GROUP BY r.recordType, r.category
        ORDER BY SUM(r.amount) DESC, r.category ASC
        """
    )
    fun sumByCategory(personId: Int, from: LocalDate, to: LocalDate): List<PersonalTotalRow>

    /**
     * Categories a person has used, most frequent first.
     *
     * @param personId   owner.
     * @param recordType direction name.
     *
     * @return distinct labels.
     */
    @Query(
        """
        SELECT r.category FROM PersonalRecordEntity r
        WHERE r.personId = :personId AND r.recordType = :recordType
        GROUP BY r.category
        ORDER BY COUNT(r) DESC, r.category ASC
        """
    )
    fun findCategories(personId: Int, recordType: String): List<String>
}

/**
 * Projection used by [PersonalRecordJpaRepository.sumByCategory].
 */
interface PersonalTotalRow {
    /** [tk.vhhg.choredebt.model.PersonalRecordType] name. */
    val recordType: String
    /** Category label. */
    val category: String
    /** Positive sum in cents. */
    val amount: Long
}
