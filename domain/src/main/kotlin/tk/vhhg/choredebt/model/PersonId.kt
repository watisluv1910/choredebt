package tk.vhhg.choredebt.model

/**
 * Represents a persisted person identifier.
 *
 * Natural order is numeric (`value`), the same order used to keep
 * [DebtOperation.person1] / [DebtOperation.person2] sorted.
 *
 */
@JvmInline
value class PersonId(val value: Int) : Comparable<PersonId> {
    override fun compareTo(other: PersonId): Int = value.compareTo(other.value)
}
