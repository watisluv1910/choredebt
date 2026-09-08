package tk.vhhg.choredebt.model

import java.time.Instant

/**
 * Represents one logical debt split: all [DebtOperation]s that share a
 * `transactionId`.
 *
 * `reason` and `createdAt` are identical across `operations`
 * (written together by the each-owe / split flow). `operations` is non-empty
 * and ordered by operation `id` ascending when built for history display.
 *
 */
data class HistoryTransaction(
    val transactionId: Long,
    val reason: String,
    val createdAt: Instant,
    val operations: List<DebtOperation>,
)
