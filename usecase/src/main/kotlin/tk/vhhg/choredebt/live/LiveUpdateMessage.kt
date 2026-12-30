package tk.vhhg.choredebt.live

import tk.vhhg.choredebt.model.GroupId

/**
 * Compact Postgres NOTIFY payload for live UI refresh.
 *
 * Wire format: `DEBTS|CHORES|MEMBERS:<groupId>:<refreshSplitter>`.
 */
data class LiveUpdateMessage(
    val kind: Kind,
    val groupId: GroupId,
    val refreshSplitter: Boolean = false,
) {
    enum class Kind { DEBTS, CHORES, MEMBERS }

    fun encode(): String = "${kind.name}:${groupId.value}:$refreshSplitter"

    companion object {
        const val CHANNEL = "choredebt_live"

        fun decode(payload: String): LiveUpdateMessage? {
            val parts = payload.split(':')
            if (parts.size != 3) return null
            val kind = Kind.entries.find { it.name == parts[0] } ?: return null
            val groupId = parts[1].toIntOrNull() ?: return null
            val refresh = parts[2].toBooleanStrictOrNull() ?: return null
            return LiveUpdateMessage(kind, GroupId(groupId), refresh)
        }
    }
}
