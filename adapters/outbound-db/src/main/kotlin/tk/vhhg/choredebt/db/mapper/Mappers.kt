package tk.vhhg.choredebt.db.mapper

import tk.vhhg.choredebt.db.entity.DebtOperationEntity
import tk.vhhg.choredebt.db.entity.toPerson
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OperationType
import java.time.Instant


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
)

private const val MILLI_MULTIPLIER = 1000
