package tk.vhhg.choredebt.div.sse

import tools.jackson.databind.json.JsonMapper

/**
 * Payload for SSE event `debts.update`.
 *
 * @param debtsCard rebuilt balances card JSON
 * @param latestTransactionId newest `transactionId`, or `-1` when history is empty
 * @param latestHistoryJson matching history (or empty-state) card JSON
 */
data class DebtsUpdate(
    val debtsCard: String,
    val latestTransactionId: Long? = null,
    val latestHistoryJson: String? = null,
) {
    /**
     * Serializes `debtsCard` plus nullable latest-history fields.
     *
     * @return JSON object string
     */
    fun toJson(): String {
        val mapper = JsonMapper.builder().build()
        val node = mapper.createObjectNode()
        node.put("debtsCard", debtsCard)
        if (latestTransactionId == null) node.putNull("latestTransactionId")
        else node.put("latestTransactionId", latestTransactionId)
        if (latestHistoryJson == null) node.putNull("latestHistoryJson")
        else node.put("latestHistoryJson", latestHistoryJson)
        return mapper.writeValueAsString(node)
    }
}
