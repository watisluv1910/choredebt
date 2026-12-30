package tk.vhhg.choredebt.web

import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.BrowserLogin
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.port.BrowserLoginPort
import tk.vhhg.choredebt.service.AppProperties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class AuthPageControllerTest {

    private val controller = AuthPageController(
        StubBrowserLogin, WebAuthSupport(StubAuthRepository, WebProperties()), AppProperties(),
    )
    private val request = MockHttpServletRequest("GET", "/login")
    private val response = MockHttpServletResponse()

    @Test
    fun signedInPersonGoesStraightToTheRequestedPage() {
        val ann = WebUser(PersonId(1), "ann")
        assertEquals("redirect:/invite/token", controller.login(ann, "/invite/token", request, response))
        assertEquals("redirect:/invite/token", controller.register(ann, "/invite/token", request, response))
        listOf(null, "https://evil.example.com", "//evil.example.com", "/app/{x}").forEach { page ->
            assertEquals("redirect:${WebAuthSupport.HOME}", controller.login(ann, page, request, response), page)
        }
    }

    @Test
    fun strangerSignsInFirst() {
        assertEquals("redirect:https://auth.example.com", controller.login(null, "/invite/token", request, response))
        assertNotNull(response.getCookie(WebAuthSupport.NEXT))
    }
}

private object StubBrowserLogin : BrowserLoginPort {
    override fun begin(redirectUri: String, registration: Boolean) =
        BrowserLogin("https://auth.example.com", "state", "nonce", "verifier")

    override fun complete(code: String, redirectUri: String, login: BrowserLogin) = AuthResult.LoginExpired
    override fun accountUrl() = "https://auth.example.com/account"
}

private object StubAuthRepository : AuthRepository {
    override fun login(username: String, password: String) = AuthResult.PasswordIncorrect
    override fun register(username: String, password: String) = AuthResult.PasswordIncorrect
    override fun requestPasswordReset(username: String) = Unit
    override fun refresh(refreshToken: String) = AuthResult.LoginExpired
    override fun logout(refreshToken: String) = Unit
    override fun extractUsernameAndPersonId(token: String) = null
}
