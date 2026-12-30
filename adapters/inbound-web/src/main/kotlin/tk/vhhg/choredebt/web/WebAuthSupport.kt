package tk.vhhg.choredebt.web

import jakarta.servlet.http.Cookie
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Component
import tk.vhhg.choredebt.port.AuthRepository

/**
 * Cookie-based access/refresh tokens and double-submit CSRF for the browser adapter.
 *
 * Access and refresh cookies are HTTP-only. The CSRF cookie is readable by
 * JavaScript. All cookies use path `/`, `SameSite=Lax`, a 7-day
 * max age (unless clearing), and `Secure` when
 * [WebProperties.secureCookies] is `true`.
 *
 */
@Component
class WebAuthSupport(
    private val authRepository: AuthRepository,
    private val webProperties: WebProperties,
) {
    /**
     * Resolve the signed-in user from cookies, refreshing the access token when needed.
     *
     * Tries [ACCESS] first. If that token is missing or invalid, uses
     * [REFRESH] to obtain a new pair, writes them, and extracts the user
     * from the new access token. Returns `null` when neither cookie yields
     * a session.
     *
     * @param request incoming request.
     * @param response used to write rotated tokens.
     *
     * @return signed-in user, or `null` if anonymous.
     */
    fun readUser(request: HttpServletRequest, response: HttpServletResponse): WebUser? {
        cookie(request, ACCESS)?.let { token ->
            authRepository.extractUsernameAndPersonId(token)?.let { return WebUser(it.second, it.first) }
        }
        val refresh = cookie(request, REFRESH) ?: return null
        val pair = authRepository.refresh(refresh) ?: return null
        writeTokens(response, pair.first, pair.second)
        return authRepository.extractUsernameAndPersonId(pair.first)?.let { WebUser(it.second, it.first) }
    }

    /**
     * Write access and refresh cookies (HTTP-only).
     *
     * @param response HTTP response.
     * @param access access token value.
     * @param refresh refresh token value.
     */
    fun writeTokens(response: HttpServletResponse, access: String, refresh: String) {
        response.addCookie(tokenCookie(ACCESS, access, httpOnly = true))
        response.addCookie(tokenCookie(REFRESH, refresh, httpOnly = true))
    }

    /**
     * Expire access and refresh cookies (logout).
     *
     * @param response HTTP response.
     */
    fun clear(response: HttpServletResponse) {
        response.addCookie(tokenCookie(ACCESS, "", httpOnly = true, maxAge = 0))
        response.addCookie(tokenCookie(REFRESH, "", httpOnly = true, maxAge = 0))
    }

    /**
     * Return the existing CSRF cookie, or mint one and set [CSRF].
     *
     * The interceptor asks before and after the handler; a token minted for
     * this request is remembered, so the page and the cookie always agree.
     *
     * @param request incoming request.
     * @param response used when a new token must be issued.
     *
     * @return CSRF token string.
     */
    fun csrfToken(request: HttpServletRequest, response: HttpServletResponse): String {
        cookie(request, CSRF)?.let { return it }
        (request.getAttribute(CSRF_ATTR) as? String)?.let { return it }
        val token = java.util.UUID.randomUUID().toString()
        request.setAttribute(CSRF_ATTR, token)
        response.addCookie(tokenCookie(CSRF, token, httpOnly = false))
        return token
    }

    /**
     * Check the double-submit CSRF token on unsafe HTTP methods.
     *
     * `GET`, `HEAD`, and `OPTIONS` always pass. Other methods
     * require cookie [CSRF] to equal header `X-XSRF-TOKEN` or
     * parameter `_csrf`.
     *
     * @param request incoming request.
     *
     * @return `true` when the request is allowed.
     */
    fun validCsrf(request: HttpServletRequest): Boolean {
        if (request.method.equals("GET", true) ||
            request.method.equals("HEAD", true) ||
            request.method.equals("OPTIONS", true)
        ) return true
        val cookie = cookie(request, CSRF) ?: return false
        val submitted = request.getHeader("X-XSRF-TOKEN") ?: request.getParameter("_csrf") ?: return false
        return cookie == submitted
    }

    private fun tokenCookie(name: String, value: String, httpOnly: Boolean, maxAge: Int = 7 * 24 * 3600): Cookie =
        Cookie(name, value).apply {
            path = "/"
            isHttpOnly = httpOnly
            secure = webProperties.secureCookies
            this.maxAge = maxAge
            setAttribute("SameSite", "Lax")
        }

    private fun cookie(request: HttpServletRequest, name: String): String? =
        request.cookies?.firstOrNull { it.name == name && it.value.isNotBlank() }?.value

    /**
     * Cookie and request-attribute names used by this adapter.
     */
    companion object {
        /** HTTP-only access-token cookie. */
        const val ACCESS = "ACCESS_TOKEN"
        /** HTTP-only refresh-token cookie. */
        const val REFRESH = "REFRESH_TOKEN"
        /** Non-HTTP-only CSRF cookie compared to `X-XSRF-TOKEN` / `_csrf`. */
        const val CSRF = "XSRF-TOKEN"
        /** [HttpServletRequest] attribute holding [WebUser]. */
        const val USER_ATTR = "webUser"
        private const val CSRF_ATTR = "webCsrfToken"
    }
}
