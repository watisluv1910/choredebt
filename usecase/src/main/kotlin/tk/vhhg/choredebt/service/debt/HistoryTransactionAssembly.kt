package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.HistoryTransaction
import tk.vhhg.choredebt.model.PersonId

/**
 * Assemble a [HistoryTransaction] from operations that share one transaction id.
 *
 * Returns `null` when the list is empty. Otherwise sorts by [DebtOperation.id]
 * and copies `transactionId`, `reason`, and `createdAt` from the first row.
 *
 * @return assembled transaction, or `null` if there are no operations.
 */
internal fun List<DebtOperation>.toHistoryTransaction(): HistoryTransaction? {
    if (isEmpty()) return null
    val ordered = sortedBy { it.id }
    val head = ordered.first()
    return HistoryTransaction(
        transactionId = head.transactionId,
        reason = head.reason,
        createdAt = head.createdAt,
        operations = ordered,
    )
}

/**
 * Group operations by the person on the other side of `personId`.
 *
 * @param personId one side of every operation.
 *
 * @return counterpart id to their operations.
 */
internal fun List<DebtOperation>.byCounterpart(personId: PersonId): Map<PersonId, List<DebtOperation>> =
    groupBy { if (it.person1.id == personId) it.person2.id else it.person1.id }
