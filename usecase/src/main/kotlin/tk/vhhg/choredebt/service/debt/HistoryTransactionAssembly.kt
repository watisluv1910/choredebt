package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.HistoryTransaction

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
