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
    fun loginReturnsTokensOnSuccess() {
        val controller = AuthController(FakeAuthRepository(AuthResult.Success("access-token" to "refresh-token")))

        assertEquals(
            AuthResponse("access-token", "refresh-token"),
            controller.login(LoginRequest("alice", "secret")),
        )
    }

    @Test
    fun restoreNeedsOnlyUsername() {
        val repo = FakeAuthRepository()

        AuthController(repo).restore(RestoreRequest(username = "alice"))

        assertEquals("alice", repo.resetUsername)
    }

    @Test
    fun registerReturns400ForInvalidUsernameAndWeakPassword() {
        val reasons = mapOf(
            AuthResult.InvalidUsername to "Invalid username",
            AuthResult.PasswordTooWeak to "Password is too weak",
        )
        for ((result, reason) in reasons) {
            val error = assertFailsWith<ResponseStatusException> {
                AuthController(FakeAuthRepository(result)).register(RegisterRequest("-bad", "secret"))
            }

            assertEquals(HttpStatus.BAD_REQUEST, error.statusCode)
            assertEquals(reason, error.reason)
        }
    }

    @Test
    fun rejectedCredentialsAreUnauthorized() {
        val controller = AuthController(FakeAuthRepository(AuthResult.PasswordIncorrect))

        assertEquals(HttpStatus.UNAUTHORIZED, statusOf { controller.login(LoginRequest("alice", "nope")) })
        assertEquals(HttpStatus.UNAUTHORIZED, statusOf { controller.register(RegisterRequest("alice", "nope")) })
    }

    @Test
    fun refreshKeepsTokenUsableDuringOutage() {
        assertEquals(
            HttpStatus.BAD_REQUEST,
            statusOf { AuthController(FakeAuthRepository(AuthResult.LoginExpired)).refresh(RefreshRequest("r")) },
        )
        assertEquals(
            HttpStatus.SERVICE_UNAVAILABLE,
            statusOf { AuthController(FakeAuthRepository(AuthResult.Unavailable)).refresh(RefreshRequest("r")) },
        )
    }

    private fun statusOf(call: () -> Unit) = assertFailsWith<ResponseStatusException> { call() }.statusCode
}

private class FakeAuthRepository(
    private val result: AuthResult = AuthResult.PasswordIncorrect,
) : AuthRepository {
    var resetUsername: String? = null

    override fun login(username: String, password: String): AuthResult = result

    override fun register(username: String, password: String): AuthResult = result

    override fun requestPasswordReset(username: String) {
        resetUsername = username
    }

    override fun refresh(refreshToken: String): AuthResult = result

    override fun logout(refreshToken: String) = error("not used")

    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? = error("not used")
}
