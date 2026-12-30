@file:Suppress("JpaDataSourceORMInspection")

package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.SequenceGenerator
import jakarta.persistence.Table
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PersonalRecord
import tk.vhhg.choredebt.model.PersonalRecordId
import tk.vhhg.choredebt.model.PersonalRecordType
import java.time.LocalDate

/**
 * JPA mapping of [PersonalRecord] onto the `personal_records` table.
 *
 * `amount` is a positive value in cents; `record_type` holds the
 * [PersonalRecordType] name.
 *
 */
@Entity
@Table(name = "personal_records")
class PersonalRecordEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "personal_records_seq")
    @SequenceGenerator(
        name = "personal_records_seq",
        sequenceName = "personal_records_id_seq",
        allocationSize = 1,
    )
    val id: Long = 0,

    @Column(name = "person_id", nullable = false)
    val personId: Int,

    @Column(name = "record_type", nullable = false)
    val recordType: String,

    @Column(name = "amount", nullable = false)
    val amount: Long,

    @Column(name = "category", nullable = false)
    val category: String,

    @Column(name = "note", nullable = false)
    val note: String,

    @Column(name = "record_date", nullable = false)
    val recordDate: LocalDate,
)

/**
 * Maps this row to [PersonalRecord].
 *
 * @return domain record.
 */
fun PersonalRecordEntity.toDomain() = PersonalRecord(
    id = PersonalRecordId(id),
    personId = PersonId(personId),
    type = PersonalRecordType.valueOf(recordType),
    amount = amount,
    category = category,
    note = note,
    date = recordDate,
)

/**
 * Maps this record to a [PersonalRecordEntity].
 *
 * A domain id of `0` lets JPA generate a new key.
 *
 * @return persistable row.
 */
fun PersonalRecord.toEntity() = PersonalRecordEntity(
    id = id.value,
    personId = personId.value,
    recordType = type.name,
    amount = amount,
    category = category,
    note = note,
    recordDate = date,
)
