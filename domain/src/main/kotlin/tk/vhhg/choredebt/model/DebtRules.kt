package tk.vhhg.choredebt.model

/**
 * Defines shared limits and arithmetic for debt operations.
 */
object DebtRules {
    /** Longest stored [DebtOperation.reason]. */
    const val MAX_REASON_LENGTH = 255

    /**
     * Compute one person's share of `amount`.
     *
     * A remainder rounds the share away from zero by one cent, so the shares
     * always cover the whole amount for positive and negative totals alike.
     *
     * @param amount       signed total in cents.
     * @param participants positive number of people sharing the total.
     *
     * @return signed share in cents.
     *
     * @throws IllegalArgumentException if `participants` is not positive.
     */
    fun share(amount: Long, participants: Int): Long {
        require(participants > 0) { "At least one participant is required" }
        val share = amount / participants
        return when {
            amount % participants == 0L -> share
            amount > 0 -> share + 1
            else -> share - 1
        }
    }
}
