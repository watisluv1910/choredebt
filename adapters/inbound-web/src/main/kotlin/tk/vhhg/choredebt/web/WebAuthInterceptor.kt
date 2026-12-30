package tk.vhhg.choredebt.web

import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.ModelAndView
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.port.NoOpPushDeliveryPort
import tk.vhhg.choredebt.port.PushDeliveryPort

/**
 * Session and CSRF gate for the browser adapter.
 *
 * Registered by [WebMvcConfig] on `/`, `/login`, `/login/callback`,
 * `/register`, `/logout`, and the `/invite` and `/app` prefixes.
 *
 * - Rejects unsafe methods with `403` when CSRF does not match
 *   (see [validCsrf][WebAuthSupport.validCsrf]).
 * - Resolves [WebUser] via [readUser][WebAuthSupport.readUser]
 *   and stores it as request attribute [WebAuthSupport.USER_ATTR].
 * - Anonymous access is allowed only on [PUBLIC_PATHS] and for looking at
 *   an invitation; other paths redirect to `/` and are opened after login.
 *   HTMX gets `HX-Redirect` instead, otherwise it would swap the login page
 *   into the current panel, and the event stream gets `401`.
 * - Marks pages as private: they are never stored by caches and never framed.
 * - After the handler, adds `currentUser`, `csrfToken`, `pushKey`, and
 *   `nav` to the Thymeleaf model. Redirects are left alone: Spring would
 *   append those values to the target URL.
 *
 */
@Component
class WebAuthInterceptor(
    private val auth: WebAuthSupport,
    private val push: PushDeliveryPort = NoOpPushDeliveryPort,
) : HandlerInterceptor {

    private val log = KotlinLogging.logger {}

    /**
     * Validate CSRF, attach [WebUser] when a session exists, and require
     * a session on non-public paths.
     *
     * @param request current request.
     * @param response current response.
     * @param handler selected handler.
     *
     * @return `false` when the request is rejected or redirected.
     */
    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        val path = request.requestURI
        if (!auth.validCsrf(request)) {
            log.warn(AppMarkers.AUTH) { "csrf rejected ${request.method} $path" }
            response.sendError(HttpStatus.FORBIDDEN.value(), "CSRF")
            return false
        }

        val user = auth.readUser(request, response)
        if (user != null) {
            request.setAttribute(WebAuthSupport.USER_ATTR, user)
            LogContext.setPerson(user.personId)
        }

        auth.csrfToken(request, response)
        response.setHeader("Cache-Control", "no-store")
        response.setHeader("X-Content-Type-Options", "nosniff")
        response.setHeader("X-Frame-Options", "DENY")
        response.setHeader("Referrer-Policy", "same-origin")
        if (path in PUBLIC_PATHS || request.method == "GET" && path.startsWith("/invite/")) {
            log.debug(markerFor(path)) { "web ${request.method} $path" }
            return true
        }

        if (user == null) {
            log.debug(AppMarkers.AUTH) { "web unauthenticated ${request.method} $path" }
            requireLogin(request, response)
            return false
        }

        log.debug(markerFor(path)) { "web ${request.method} $path" }
        return true
    }

    /**
     * Expose the signed-in user, CSRF token, push key, and current path to the view.
     *
     * @param request current request.
     * @param response current response.
     * @param handler selected handler.
     * @param modelAndView view to populate; ignored when `null`.
     */
    override fun postHandle(
        request: HttpServletRequest,
        response: HttpServletResponse,
        handler: Any,
        modelAndView: ModelAndView?,
    ) {
        if (modelAndView == null || modelAndView.viewName?.startsWith("redirect:") == true) return
        modelAndView.addObject("currentUser", request.getAttribute(WebAuthSupport.USER_ATTR) as? WebUser)
        modelAndView.addObject("csrfToken", auth.csrfToken(request, response))
        modelAndView.addObject("pushKey", push.publicKey)
        modelAndView.addObject("nav", request.requestURI)
    }

    /**
     * Drop request-scoped MDC keys after the handler finishes.
     */
    override fun afterCompletion(
        request: HttpServletRequest,
        response: HttpServletResponse,
        handler: Any,
        ex: Exception?,
    ) {
        LogContext.clear()
    }

    private fun requireLogin(request: HttpServletRequest, response: HttpServletResponse) {
        when {
            request.getHeader("HX-Request") != null -> {
                response.status = HttpStatus.UNAUTHORIZED.value()
                response.setHeader("HX-Redirect", "/")
            }
            request.requestURI == "/app/events" -> response.status = HttpStatus.UNAUTHORIZED.value()
            else -> {
                if (request.method == "GET" && request.getHeader("Accept").orEmpty().contains("text/html")) {
                    auth.writeNext(response, listOfNotNull(request.requestURI, request.queryString).joinToString("?"))
                }
                response.sendRedirect("/")
            }
        }
    }

    private fun markerFor(path: String) = when {
        path.startsWith("/app/events") -> AppMarkers.LIVE
        path.startsWith("/app/history") -> AppMarkers.HISTORY
        path.startsWith("/app/personal") -> AppMarkers.PERSONAL
        path.startsWith("/app/chores/settings") -> AppMarkers.SETTINGS
        path.startsWith("/app/chores") || path.startsWith("/app/leaderboard") -> AppMarkers.CHORE
        path.startsWith("/app/profile") -> AppMarkers.SETTINGS
        path.startsWith("/app/push") -> AppMarkers.PUSH
        path.startsWith("/app/debts") -> AppMarkers.DEBT
        else -> AppMarkers.AUTH
    }

    private companion object {
        val PUBLIC_PATHS = setOf("/", "/login", AuthPageController.CALLBACK_PATH, "/register")
    }
}
