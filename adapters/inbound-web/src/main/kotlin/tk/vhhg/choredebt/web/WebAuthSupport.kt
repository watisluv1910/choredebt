package tk.vhhg.choredebt.web

import jakarta.servlet.http.Cookie
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Component
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.BrowserLogin
import tk.vhhg.choredebt.port.AuthRepository
import java.security.MessageDigest
import java.util.Base64

/**
 * Cookie-based access/refresh tokens, login state, and double-submit CSRF for the browser adapter.
 *
 * Tokens come from the identity provider and are kept only in HTTP-only
 * cookies, so any replica can serve any request. The CSRF cookie is readable by
 * JavaScript. All cookies use `SameSite=Lax` and `Secure` when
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
     * from the new access token. Cookies of a session that is over are cleared;
     * they are kept when the provider merely did not answer. Returns `null`
     * when neither cookie yields a session.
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
        val result = authRepository.refresh(refresh)
        if (result == AuthResult.LoginExpired) clear(response)
        val tokens = (result as? AuthResult.Success)?.tokens ?: return null
        writeTokens(response, tokens.first, tokens.second)
        return authRepository.extractUsernameAndPersonId(tokens.first)?.let { WebUser(it.second, it.first) }
    }

    /**
     * Write access and refresh cookies (HTTP-only).
     *
     * @param response HTTP response.
     * @param access access token value.
     * @param refresh refresh token value.
     */
    fun writeTokens(response: HttpServletResponse, access: String, refresh: String) {
        response.addCookie(newCookie(ACCESS, access))
        response.addCookie(newCookie(REFRESH, refresh))
    }

    /**
     * End the provider session and expire access and refresh cookies (logout).
     *
     * @param request incoming request.
     * @param response HTTP response.
     */
    fun signOut(request: HttpServletRequest, response: HttpServletResponse) {
        cookie(request, REFRESH)?.let(authRepository::logout)
        clear(response)
    }

    /**
     * Keep the secrets of a started login until the provider sends the browser back.
     *
     * @param response HTTP response.
     * @param login login prepared by [tk.vhhg.choredebt.port.BrowserLoginPort.begin].
     */
    fun writeLogin(response: HttpServletResponse, login: BrowserLogin) {
        val value = listOf(login.state, login.nonce, login.codeVerifier).joinToString(".")
        response.addCookie(newCookie(LOGIN, value, maxAge = LOGIN_MAX_AGE, path = LOGIN_PATH))
    }

    /**
     * Take the started login that matches the provider's answer; it can be used once.
     *
     * @param request incoming request.
     * @param response used to expire the cookie.
     * @param state `state` from the provider's answer.
     *
     * @return login secrets, or `null` when this browser did not start such a login.
     */
    fun takeLogin(request: HttpServletRequest, response: HttpServletResponse, state: String?): BrowserLogin? {
        val parts = cookie(request, LOGIN)?.split('.') ?: return null
        response.addCookie(newCookie(LOGIN, "", maxAge = 0, path = LOGIN_PATH))
        if (parts.size != 3 || !sameValue(parts[0], state.orEmpty())) return null
        return BrowserLogin(url = "", state = parts[0], nonce = parts[1], codeVerifier = parts[2])
    }

    /**
     * Tell whether a page may be opened after login.
     *
     * Only pages of the app and invitations are accepted, so the login cannot
     * be used to send somebody to another site. Spring would take braces for
     * template variables of a redirect.
     *
     * @param page path with an optional query.
     *
     * @return `true` for an acceptable page.
     */
    fun isNextAllowed(page: String): Boolean = NEXT_PREFIXES.any(page::startsWith) && '{' !in page

    /**
     * Remember the page to open after login, if it is [acceptable][isNextAllowed].
     *
     * @param response HTTP response.
     * @param page path with an optional query.
     */
    fun writeNext(response: HttpServletResponse, page: String) {
        if (!isNextAllowed(page)) return
        val value = Base64.getUrlEncoder().withoutPadding().encodeToString(page.toByteArray())
        response.addCookie(newCookie(NEXT, value, maxAge = LOGIN_MAX_AGE))
    }

    /**
     * Take the page remembered by [writeNext].
     *
     * @param request incoming request.
     * @param response used to expire the cookie.
     *
     * @return remembered page, or `/app/debts`.
     */
    fun takeNext(request: HttpServletRequest, response: HttpServletResponse): String {
        val value = cookie(request, NEXT) ?: return HOME
        response.addCookie(newCookie(NEXT, "", maxAge = 0))
        return runCatching { String(Base64.getUrlDecoder().decode(value)) }.getOrNull()
            ?.takeIf(::isNextAllowed)
            ?: HOME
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
        response.addCookie(newCookie(CSRF, token, httpOnly = false))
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
        return sameValue(cookie, submitted)
    }

    private fun clear(response: HttpServletResponse) {
        response.addCookie(newCookie(ACCESS, "", maxAge = 0))
        response.addCookie(newCookie(REFRESH, "", maxAge = 0))
    }

    private fun sameValue(expected: String, actual: String): Boolean =
        MessageDigest.isEqual(expected.toByteArray(), actual.toByteArray())

    private fun newCookie(
        name: String,
        value: String,
        httpOnly: Boolean = true,
        maxAge: Int = SESSION_MAX_AGE,
        path: String = "/",
    ): Cookie =
        Cookie(name, value).apply {
            this.path = path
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
        /** HTTP-only cookie with `state`, `nonce`, and PKCE verifier of a started login. */
        const val LOGIN = "LOGIN_STATE"
        /** HTTP-only cookie with the page to open after login. */
        const val NEXT = "LOGIN_NEXT"
        /** Page opened after login when no other was requested. */
        const val HOME = "/app/debts"
        /** [HttpServletRequest] attribute holding [WebUser]. */
        const val USER_ATTR = "webUser"
        private const val CSRF_ATTR = "webCsrfToken"
        private const val LOGIN_PATH = "/login"
        private const val LOGIN_MAX_AGE = 10 * 60
        /** Same as the idle time of a session in the shipped Keycloak realm. */
        private const val SESSION_MAX_AGE = 30 * 24 * 3600
        private val NEXT_PREFIXES = listOf("/app/", "/invite/")
    }
}
