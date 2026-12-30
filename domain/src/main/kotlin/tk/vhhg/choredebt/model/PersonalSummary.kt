package tk.vhhg.choredebt.model

/**
 * Represents the total of one category within a period.
 *
 * `amount` is a positive sum in cents.
 *
 */
data class PersonalCategoryTotal(
    val type: PersonalRecordType,
    val category: String,
    val amount: Long,
)

/**
 * Represents a person's income and expenses within a period.
 *
 * `categories` holds one row per used category, largest first. The totals are
 * derived from it, so they always match the rows shown next to them.
 *
 */
data class PersonalSummary(
    val categories: List<PersonalCategoryTotal>,
) {
    /** Sum of income in cents. */
    val income: Long = total(PersonalRecordType.INCOME)
    /** Sum of expenses in cents. */
    val expense: Long = total(PersonalRecordType.EXPENSE)
    /** Income minus expenses in cents; negative when more was spent. */
    val balance: Long = income - expense

    /**
     * Rows of one direction.
     *
     * @param type direction to keep.
     *
     * @return matching rows, largest first.
     */
    fun of(type: PersonalRecordType): List<PersonalCategoryTotal> = categories.filter { it.type == type }

    /**
     * Share of a category within its direction.
     *
     * @param row one of [categories].
     *
     * @return whole percent from `0` to `100`.
     */
    fun share(row: PersonalCategoryTotal): Int {
        val total = total(row.type)
        return if (total == 0L) 0 else (row.amount.toDouble() / total * 100).toInt()
    }

    private fun total(type: PersonalRecordType): Long = of(type).sumOf { it.amount }
}
