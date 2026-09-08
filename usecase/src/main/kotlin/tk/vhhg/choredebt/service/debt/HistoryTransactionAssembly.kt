package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.HistoryTransaction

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
