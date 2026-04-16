package tk.vhhg.choredebt.model

@JvmInline
value class PersonId(val value: Int) : Comparable<PersonId> {
    override fun compareTo(other: PersonId): Int = value.compareTo(other.value)
}
