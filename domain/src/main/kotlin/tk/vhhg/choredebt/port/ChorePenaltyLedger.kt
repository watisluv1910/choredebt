package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.ChoreEventId
import java.time.LocalDate

/**
 * Records that automatic fines for an open chore event were applied on a local date.
 *
 * Inserts are unique on `(eventId, localDate)` so a second worker cannot fine twice.
 */
fun interface ChorePenaltyLedger {
    /**
     * Claim the right to apply penalties for `eventId` on `localDate`.
     *
     * @return `true` if this caller won the claim; `false` if already claimed.
     */
    fun tryClaim(eventId: ChoreEventId, localDate: LocalDate): Boolean
}

/** Always succeeds; used by unit tests without a database. */
object AlwaysClaimChorePenaltyLedger : ChorePenaltyLedger {
    override fun tryClaim(eventId: ChoreEventId, localDate: LocalDate): Boolean = true
}
