package tk.vhhg.choredebt.model

enum class OperationType(val str: String) {
    CHORE("chore"),
    DEBT("debt"),
    RETURN("return");

    companion object {
        fun fromString(str: String): OperationType? = when (str) {
            DEBT.str -> DEBT
            RETURN.str -> RETURN
            CHORE.str -> CHORE
            else -> null
        }
    }
}
