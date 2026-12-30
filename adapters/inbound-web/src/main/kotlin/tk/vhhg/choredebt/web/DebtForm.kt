package tk.vhhg.choredebt.web

/**
 * Values typed into the debt form, shown again when the operation is rejected.
 *
 * @param amount raw `amount` field.
 * @param reason raw `reason` field.
 * @param memberIds selected person ids.
 */
data class DebtForm(
    val amount: String = "",
    val reason: String = "",
    val memberIds: Set<Int> = emptySet(),
) {
    /** Whether `personId` is one of the selected members. */
    fun memberSelected(personId: Int): Boolean = personId in memberIds
}
