package tk.vhhg.choredebt.div.sse

import tools.jackson.databind.json.JsonMapper

data class DebtsUpdate(
    val debtsCard: String,
    val latestOperationId: Long? = null,
    val latestHistoryJson: String? = null,
) {
    fun toJson(): String {
        val mapper = JsonMapper.builder().build()
        val node = mapper.createObjectNode()
        node.put("debtsCard", debtsCard)
        if (latestOperationId == null) node.putNull("latestOperationId")
        else node.put("latestOperationId", latestOperationId)
        if (latestHistoryJson == null) node.putNull("latestHistoryJson")
        else node.put("latestHistoryJson", latestHistoryJson)
        return mapper.writeValueAsString(node)
    }
}
