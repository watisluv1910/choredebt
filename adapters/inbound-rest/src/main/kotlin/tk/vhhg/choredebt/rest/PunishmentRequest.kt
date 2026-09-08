package tk.vhhg.choredebt.rest

/**
 * JSON body for `POST /punish` (only when `chore.legacy-punish-http` is `true`).
 *
 * @param punishedOne numeric id of the person who owes the fine.
 * @param other       numeric id of the counterpart.
 * @param amount      signed amount in cents, same units as [tk.vhhg.choredebt.service.chore.PunishmentService].
 * @param reason      free-text reason stored on the operation.
 */
data class PunishmentRequest(
    val punishedOne: Int,
    val other: Int,
    val amount: Long,
    val reason: String
)
