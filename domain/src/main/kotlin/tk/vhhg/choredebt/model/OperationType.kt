package tk.vhhg.choredebt.model

/**
 * Defines the stored kind of a [DebtOperation].
 *
 * `str` is the wire / persistence token.
 *
 */
enum class OperationType(val str: String) {
    /** Automatic or manual chore fine. */
    CHORE("chore"),
    /** New obligation (does not merely close an existing balance). */
    DEBT("debt"),
    /** Repayment that reduces an existing balance. */
    RETURN("return");

    companion object {
        /**
         * Parse a persisted or wire token into [OperationType].
         *
         * @param str value such as `chore`, `debt`, or `return`.
         *
         * @return matching constant, or `null` if `str` is unknown.
         */
        fun fromString(str: String): OperationType? = when (str) {
            DEBT.str -> DEBT
            RETURN.str -> RETURN
            CHORE.str -> CHORE
            else -> null
        }
    }
}
