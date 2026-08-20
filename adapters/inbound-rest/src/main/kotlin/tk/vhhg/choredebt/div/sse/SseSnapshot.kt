package tk.vhhg.choredebt.div.sse

import tools.jackson.databind.json.JsonMapper

data class SseSnapshot(
    val cards: Map<String, String>,
    val latestOperationId: Long? = null,
    val latestHistoryJson: String? = null,
) {
    fun toJson(): String {
        val mapper = JsonMapper.builder().build()
        val node = mapper.createObjectNode()
        val cardsNode = node.putObject("cards")
        for ((id, json) in cards) {
            cardsNode.put(id, json)
        }
        if (latestOperationId == null) node.putNull("latestOperationId")
        else node.put("latestOperationId", latestOperationId)
        if (latestHistoryJson == null) node.putNull("latestHistoryJson")
        else node.put("latestHistoryJson", latestHistoryJson)
        return mapper.writeValueAsString(node)
    }
}
