package tk.vhhg.choredebt.rest

import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AuthControllerTest {

    @Test
    fun restoreReturnsTokensOnSuccess() {
        val repo = RecordingAuthRepository(
            restoreResult = AuthResult.Success("access-token" to "refresh-token"),
        )
        val controller = AuthController(repo)

        val response = controller.restore(
            RestoreRequest(username = "alice", password = "new-pass", groupPassword = "GRP01"),
        )

        assertEquals("access-token", response.accessToken)
        assertEquals("refresh-token", response.refreshToken)
        assertEquals(
            RestoreRequest("alice", "new-pass", "GRP01"),
            repo.lastRestoreRequest,
        )
    }

    @Test
    fun restoreReturns401WhenRestoreFails() {
        val controller = AuthController(
            RecordingAuthRepository(restoreResult = AuthResult.GroupCodeIncorrect),
        )

        val error = assertFailsWith<ResponseStatusException> {
            controller.restore(
                RestoreRequest(username = "alice", password = "new-pass", groupPassword = "BAD"),
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, error.statusCode)
        assertEquals("Restore failed", error.reason)
    }
}

private class RecordingAuthRepository(
    private val restoreResult: AuthResult,
) : AuthRepository {
    var lastRestoreRequest: RestoreRequest? = null

    override fun login(username: String, password: String): AuthResult = error("not used")

    override fun register(username: String, password: String, groupPassword: String?): AuthResult =
        error("not used")

    override fun restorePassword(username: String, newPassword: String, groupPassword: String): AuthResult {
        lastRestoreRequest = RestoreRequest(username, newPassword, groupPassword)
        return restoreResult
    }

    override fun refresh(refreshToken: String): Pair<String, String>? = error("not used")

    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? = error("not used")
}
