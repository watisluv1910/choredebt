package tk.vhhg.choredebt.model

data class Person(
    val id: PersonId,
    val name: String,
    val groupId: GroupId,
    val gender: Gender = Gender.UNKNOWN,
    val dative: String? = null
) {
    init {
        require(name.isNotBlank()) { "Name must not be blank ($this)" }
    }
}
