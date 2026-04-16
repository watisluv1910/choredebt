package tk.vhhg.choredebt.db.entity


import jakarta.persistence.*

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
    val groupId: Int
)
