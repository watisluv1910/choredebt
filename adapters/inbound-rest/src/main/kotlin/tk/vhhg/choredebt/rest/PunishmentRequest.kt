package tk.vhhg.choredebt.rest

data class PunishmentRequest(
    val punishedOne: Int,
    val other: Int,
    val amount: Long,
    val reason: String
)
