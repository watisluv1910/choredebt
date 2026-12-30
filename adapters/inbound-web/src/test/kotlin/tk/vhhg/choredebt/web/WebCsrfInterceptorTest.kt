package tk.vhhg.choredebt.web

import jakarta.servlet.http.Cookie
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.web.servlet.ModelAndView
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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

    @Test
    fun unauthenticatedHtmxRequestLeavesThePage() {
        val request = MockHttpServletRequest("GET", "/app/history")
        request.addHeader("HX-Request", "true")
        val response = MockHttpServletResponse()
        assertFalse(interceptor.preHandle(request, response, Any()))
        assertEquals(401, response.status)
        assertEquals("/", response.getHeader("HX-Redirect"))
        assertNull(response.redirectedUrl)
    }

    @Test
    fun unauthenticatedEventStreamIsNotRedirected() {
        val request = MockHttpServletRequest("GET", "/app/events")
        val response = MockHttpServletResponse()
        assertFalse(interceptor.preHandle(request, response, Any()))
        assertEquals(401, response.status)
        assertNull(response.redirectedUrl)
    }

    @Test
    fun oneRequestMintsOneCsrfToken() {
        val request = MockHttpServletRequest("GET", "/")
        val response = MockHttpServletResponse()
        val page = ModelAndView("auth")
        interceptor.preHandle(request, response, Any())
        interceptor.postHandle(request, response, Any(), page)
        val cookies = response.cookies.filter { it.name == WebAuthSupport.CSRF }
        assertEquals(1, cookies.size)
        assertEquals(cookies.single().value, page.model["csrfToken"])
    }

    @Test
    fun privatePagesAreNotCached() {
        val request = MockHttpServletRequest("GET", "/")
        val response = MockHttpServletResponse()
        interceptor.preHandle(request, response, Any())
        assertEquals("no-store", response.getHeader("Cache-Control"))
        assertEquals("DENY", response.getHeader("X-Frame-Options"))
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
