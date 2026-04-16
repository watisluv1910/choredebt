package tk.vhhg.choredebt.model

data class Balance(
    val person1: Person,
    val person2: Person,
    val amount: Long
) {
    init {
        require(person1.id < person2.id) {
            "person1 must be less than person2 ($this)"
        }
    }
}
