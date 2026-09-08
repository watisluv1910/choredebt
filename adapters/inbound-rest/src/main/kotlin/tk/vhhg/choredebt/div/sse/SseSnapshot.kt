package tk.vhhg.choredebt.div.sse

import tools.jackson.databind.json.JsonMapper

/**
 * Payload for SSE event `snapshot` (first event on `GET /div/sse`).
 *
 * @param cards DivKit JSON by card id (`debtsCard`, `splitterWidget`, `nav`,
 * `profileCard`)
 * @param latestTransactionId newest `transactionId`, `-1` when history is empty, or
 * `null` when the viewer has no group members
 * @param latestHistoryJson matching history (or empty-state) card JSON
 */
data class SseSnapshot(
    val cards: Map<String, String>,
    val latestTransactionId: Long? = null,
    val latestHistoryJson: String? = null,
) {
    /**
     * Serializes `cards` plus nullable `latestTransactionId` / `latestHistoryJson`.
     *
     * @return JSON object string
     */
    fun toJson(): String {
        val mapper = JsonMapper.builder().build()
        val node = mapper.createObjectNode()
        val cardsNode = node.putObject("cards")
        for ((id, json) in cards) {
            cardsNode.put(id, json)
        }
        if (latestTransactionId == null) node.putNull("latestTransactionId")
        else node.put("latestTransactionId", latestTransactionId)
        if (latestHistoryJson == null) node.putNull("latestHistoryJson")
        else node.put("latestHistoryJson", latestHistoryJson)
        return mapper.writeValueAsString(node)
    }
}
