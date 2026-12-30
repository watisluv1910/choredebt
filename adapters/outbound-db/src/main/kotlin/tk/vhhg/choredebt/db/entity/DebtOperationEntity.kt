@file:Suppress("JpaDataSourceORMInspection")

package tk.vhhg.choredebt.db.entity


import jakarta.persistence.*

/**
 * JPA mapping of [tk.vhhg.choredebt.model.DebtOperation] onto the `debts` table.
 *
 * One directed obligation between two people in a group. `lender` /
 * `obligor` map to ordered `person1` / `person2`.
 * `amount` is a signed value in cents. `created_at` is Unix seconds.
 * `operation_id` is the shared transaction id used to group related rows.
 * `created_by` is the person who recorded the row; it is null for automatic
 * fines and for rows older than the column.
 *
 */
@Entity
@Table(name = "debts")
class DebtOperationEntity(

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "debts_seq")
    @SequenceGenerator(
        name = "debts_seq",
        sequenceName = "debts_id_seq",
        allocationSize = 1
    )
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lender", nullable = false)
    val person1: PersonEntity,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "obligor", nullable = false)
    val person2: PersonEntity,

    @Column(name = "amount", nullable = false)
    val amount: Long,

    @Column(name = "reason", nullable = false)
    val reason: String,

    @Column(name = "created_at", nullable = false)
    val createdAt: Long,

    @Column(name = "operation_type", nullable = false)
    val operationType: String,

    @Column(name = "operation_id", nullable = false)
    val transactionId: Long,

    @Column(name = "group_id", nullable = false)
    val groupId: Int,

    @Column(name = "created_by")
    val createdBy: Int? = null,
)
