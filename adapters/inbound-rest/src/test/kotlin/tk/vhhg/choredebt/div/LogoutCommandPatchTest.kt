package tk.vhhg.choredebt.div

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.json.JsonMapper

class LogoutCommandPatchTest {

    private val mapper = JsonMapper.builder().build()

    @Test
    fun logoutPatchHasNonexistentChangeAndDropTokensAction() {
        val root = mapper.readTree(logoutCommandPatch())
        val patch = root.path("patch")
        val changes = patch.path("changes")
        assertTrue(changes.isArray && changes.size() == 1, changes.toString())
        assertEquals("nonexistent", changes[0].path("id").asString())

        val actions = patch.path("on_applied_actions")
        assertTrue(actions.isArray && actions.size() == 1, actions.toString())
        assertEquals("logout", actions[0].path("log_id").asString())
        assertEquals("choredebt://drop-tokens", actions[0].path("url").asString())
    }
}
