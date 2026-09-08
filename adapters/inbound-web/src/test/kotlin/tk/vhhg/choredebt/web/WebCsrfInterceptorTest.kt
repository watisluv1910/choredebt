package tk.vhhg.choredebt.web

import jakarta.servlet.http.Cookie
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebCsrfInterceptorTest {
    private val auth = WebAuthSupport(NullAuthRepository, WebProperties())
    private val interceptor = WebAuthInterceptor(auth)

    @Test
    fun postWithoutCsrfIsForbidden() {
        val request = MockHttpServletRequest("POST", "/login")
        val response = MockHttpServletResponse()
        assertFalse(interceptor.preHandle(request, response, Any()))
        assertEquals(403, response.status)
    }

    @Test
    fun getLoginIsPublicAndIssuesCsrfCookie() {
        val request = MockHttpServletRequest("GET", "/")
        val response = MockHttpServletResponse()
        assertTrue(interceptor.preHandle(request, response, Any()))
        assertTrue(response.cookies.any { it.name == WebAuthSupport.CSRF && it.value.isNotBlank() })
    }

    @Test
    fun postWithMatchingCsrfAndTokensEntersApp() {
        val request = MockHttpServletRequest("POST", "/app/debts/split")
        request.setCookies(
            Cookie(WebAuthSupport.CSRF, "token"),
            Cookie(WebAuthSupport.ACCESS, "access"),
        )
        request.addHeader("X-XSRF-TOKEN", "token")
        val response = MockHttpServletResponse()
        assertTrue(interceptor.preHandle(request, response, Any()))
        assertEquals(PersonId(1), request.getAttribute(WebAuthSupport.USER_ATTR).let { it as WebUser }.personId)
    }

    @Test
    fun unauthenticatedAppPathRedirectsHome() {
        val request = MockHttpServletRequest("GET", "/app/debts")
        val response = MockHttpServletResponse()
        assertFalse(interceptor.preHandle(request, response, Any()))
        assertEquals("/", response.redirectedUrl)
    }
}

private object NullAuthRepository : AuthRepository {
    override fun login(username: String, password: String) = AuthResult.PasswordIncorrect
    override fun register(username: String, password: String, groupPassword: String?) = AuthResult.PasswordIncorrect
    override fun restorePassword(username: String, newPassword: String, groupPassword: String) =
        AuthResult.PasswordIncorrect
    override fun refresh(refreshToken: String) = null
    override fun extractUsernameAndPersonId(token: String) =
        if (token == "access") "ann" to PersonId(1) else null
}
