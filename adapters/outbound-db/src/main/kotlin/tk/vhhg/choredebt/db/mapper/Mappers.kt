package tk.vhhg.choredebt.db.mapper

import tk.vhhg.choredebt.db.entity.DebtOperationEntity
import tk.vhhg.choredebt.db.entity.toPerson
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant


/**
 * Maps a `debts` row to [DebtOperation].
 *
 * `createdAt` is stored as Unix seconds and converted via
 * [Instant.ofEpochMilli] after multiplying by `1000`.
 * Domain fields `cancelled` and `hasCorrespondingDebt` are not
 * columns on [DebtOperationEntity] and keep their type defaults.
 *
 * @return domain operation for this row.
 *
 * @throws IllegalArgumentException if `operationType` is not a known
 * [OperationType] string.
 */
fun DebtOperationEntity.toDebtOperation() = DebtOperation(
    id = id,
    createdAt = Instant.ofEpochMilli(createdAt*MILLI_MULTIPLIER),
    operationType = OperationType.fromString(operationType) ?:
    throw IllegalArgumentException(
        "Operation type $operationType is not defined"
    ),
    transactionId = transactionId,
    groupId = GroupId(groupId),
    person1 = person1.toPerson(),
    person2 = person2.toPerson(),
    amount = amount,
    reason = reason,
    createdBy = createdBy?.let(::PersonId),
)

private const val MILLI_MULTIPLIER = 1000
