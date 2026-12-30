package tk.vhhg.choredebt.model

/**
 * Defines limits of [PersonalRecord]s and the categories offered by default.
 *
 * Categories are free text: the defaults only save typing, and every category a
 * person has used is offered to them next to the defaults.
 *
 */
object PersonalRecordRules {
    /** Longest stored [PersonalRecord.category]. */
    const val MAX_CATEGORY_LENGTH = 40
    /** Longest stored [PersonalRecord.note]. */
    const val MAX_NOTE_LENGTH = 255
    /** Category used when a person leaves the field blank. */
    const val DEFAULT_CATEGORY = "Прочее"
    private val EXPENSE_CATEGORIES = listOf(
        "Продукты", "Кафе", "Транспорт", "Жильё", "Здоровье", "Одежда", "Развлечения", "Связь", "Подарки",
        DEFAULT_CATEGORY,
    )
    private val INCOME_CATEGORIES = listOf("Зарплата", "Подработка", "Подарки", "Проценты", DEFAULT_CATEGORY)

    /**
     * Tell whether `category` can be stored.
     *
     * @param category candidate label.
     *
     * @return `true` if it is not blank and has at most [MAX_CATEGORY_LENGTH] characters.
     */
    fun isValidCategory(category: String): Boolean =
        category.isNotBlank() && category.length <= MAX_CATEGORY_LENGTH

    /**
     * Categories offered to somebody without records.
     *
     * @param type direction of the record.
     *
     * @return labels ordered from common to rare.
     */
    fun defaultCategories(type: PersonalRecordType): List<String> = when (type) {
        PersonalRecordType.EXPENSE -> EXPENSE_CATEGORIES
        PersonalRecordType.INCOME -> INCOME_CATEGORIES
    }
}
