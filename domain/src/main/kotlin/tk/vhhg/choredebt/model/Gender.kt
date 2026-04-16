package tk.vhhg.choredebt.model

enum class Gender(val bool: Boolean?) {
    MALE(true),
    FEMALE(false),
    UNKNOWN(null)
}
fun Boolean?.toGender() = when (this) {
    true -> Gender.MALE
    false -> Gender.FEMALE
    null -> Gender.UNKNOWN
}
