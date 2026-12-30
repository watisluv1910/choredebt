package tk.vhhg.choredebt.web

import tk.vhhg.choredebt.model.PersonalRecord
import tk.vhhg.choredebt.model.PersonalRecordType
import java.time.LocalDate

/**
 * Values of the personal-record form: an empty one, a stored record, or rejected input.
 *
 * @param id record being edited, or `null` for a new one.
 * @param type income or expense.
 * @param amount raw `amount` field.
 * @param category raw `category` field.
 * @param note raw `note` field.
 * @param date raw `date` field in ISO format.
 */
data class PersonalForm(
    val id: Long? = null,
    val type: PersonalRecordType = PersonalRecordType.EXPENSE,
    val amount: String = "",
    val category: String = "",
    val note: String = "",
    val date: String = "",
) {
    companion object {
        /**
         * Fill the form from a stored record.
         *
         * @param record record to edit.
         *
         * @return form with the same values.
         */
        fun of(record: PersonalRecord) = PersonalForm(
            id = record.id.value,
            type = record.type,
            amount = WebFormats.moneyInput(record.amount),
            category = record.category,
            note = record.note,
            date = record.date.toString(),
        )

        /**
         * Empty form for a new record.
         *
         * @param type direction selected at first.
         * @param date day offered at first.
         *
         * @return form without amount and category.
         */
        fun blank(type: PersonalRecordType, date: LocalDate) = PersonalForm(type = type, date = date.toString())
    }
}
