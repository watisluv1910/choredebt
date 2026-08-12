package tk.vhhg.choredebt.div

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import tools.jackson.databind.json.JsonMapper

class NavDivControllerTest {

    private fun controller() = NavDivController(FakeNavAuthRepository(user = "me" to PersonId(1)))

    private fun cardJson(s: String) = JsonMapper.builder().build().readTree(s)

    // --- Checkpoint 2: /div/nav returns a well-formed card for an authenticated user ---

    @Test
    fun testNavEndpointReturnsWellFormedCardForAuthenticatedUser() {
        val res = controller().nav("Bearer some-token", "1.0")
        val node = cardJson(res)
        assertTrue(node.has("card"), "missing card key: $res")
        assertTrue(node.has("templates"), "missing templates key: $res")
        assertTrue(res.contains("choredebt://nav?tab=debts"), "missing debts nav item in $res")
        assertTrue(res.contains("choredebt://nav?tab=history"), "missing history nav item in $res")
    }

    @Test
    fun testNavEndpointUnauthorizedWithoutToken() {
        assertFailsWith<ResponseStatusException> {
            controller().nav(null, "1.0")
        }
    }

    @Test
    fun testNavEndpointUnauthorizedWithInvalidToken() {
        val c = NavDivController(FakeNavAuthRepository(user = null))
        assertFailsWith<ResponseStatusException> {
            c.nav("Bearer bad-token", "1.0")
        }
    }
}

private class FakeNavAuthRepository(private val user: Pair<String, PersonId>?) : AuthRepository {
    override fun login(username: String, password: String): Pair<String, String>? = null
    override fun register(username: String, password: String, groupPassword: String?): Pair<String, String>? = null
    override fun refresh(refreshToken: String): Pair<String, String>? = null
    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? = user
}