package tk.vhhg.choredebt.db.aggregate

/**
 * Spring Data projection of net signed debt between one ordered pair of people.
 *
 * Produced by [tk.vhhg.choredebt.db.DebtJpaRepository.findGroupBalance].
 * `amount` is the `SUM` of persisted row amounts in cents and follows
 * the same sign convention as [tk.vhhg.choredebt.model.DebtOperation].
 *
 */
interface BalanceAggregate {
    /**
     * First person of the ordered pair (`person1.id < person2.id`).
     *
     * @return person id stored on the `lender` column.
     */
    fun getPerson1(): Int

    /**
     * Second person of the ordered pair.
     *
     * @return person id stored on the `obligor` column.
     */
    fun getPerson2(): Int

    /**
     * Net signed amount for the pair in this group.
     *
     * @return sum of `amount` values in cents.
     */
    fun getAmount(): Long
}
