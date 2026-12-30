package tk.vhhg.choredebt.div.sse

import tools.jackson.databind.json.JsonMapper

/**
 * Payload for SSE event `profile.update`.
 *
 * `splitterWidget` is omitted from JSON when `null` (new invitation without a new member).
 *
 * @param profileCard DivKit JSON for the profile screen
 * @param splitterWidget rebuilt split / each card, or `null` to leave the client card as-is
 */
data class ProfileUpdate(
    val profileCard: String,
    val splitterWidget: String? = null,
) {
    /**
     * Serializes `profileCard` and, when present, `splitterWidget`.
     *
     * @return JSON object string
     */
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
