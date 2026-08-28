package tk.vhhg.choredebt.div.sse

import tools.jackson.databind.json.JsonMapper

data class ProfileUpdate(
    val profileCard: String,
    val splitterWidget: String? = null,
) {
    fun toJson(): String {
        val mapper = JsonMapper.builder().build()
        val node = mapper.createObjectNode()
        node.put("profileCard", profileCard)
        if (splitterWidget != null) {
            node.put("splitterWidget", splitterWidget)
        }
        return mapper.writeValueAsString(node)
    }
}
