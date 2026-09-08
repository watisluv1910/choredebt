package tk.vhhg.choredebt.web

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.ModelAndView

/**
 * Session and CSRF gate for the browser adapter.
 *
 * Registered by [WebMvcConfig] on `/`, `/login`,
 * `/register`, `/restore`, `/logout`, and the `/app` prefix.
 *
 * - Rejects unsafe methods with `403` when CSRF does not match
 *   (see [validCsrf][WebAuthSupport.validCsrf]).
 * - Resolves [WebUser] via [readUser][WebAuthSupport.readUser]
 *   and stores it as request attribute [WebAuthSupport.USER_ATTR].
 * - Anonymous access is allowed only on `/`, `/login`,
 *   `/register`, and `/restore`; other paths redirect to
 *   `/`.
 * - After the handler, adds `currentUser`, `csrfToken`, and
 *   `nav` to the Thymeleaf model.
 *
 */
@Component
class WebAuthInterceptor(
    private val auth: WebAuthSupport,
) : HandlerInterceptor {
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
        if (!auth.validCsrf(request)) {
            response.sendError(HttpStatus.FORBIDDEN.value(), "CSRF")
            return false
        }
        val user = auth.readUser(request, response)
        if (user != null) request.setAttribute(WebAuthSupport.USER_ATTR, user)
        auth.csrfToken(request, response)
        val path = request.requestURI
        val public = path == "/" || path == "/login" || path == "/register" || path == "/restore"
        if (public) return true
        if (user == null) {
            response.sendRedirect("/")
            return false
        }
        return true
    }

    /**
     * Expose the signed-in user, CSRF token, and current path to the view.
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
        val user = request.getAttribute(WebAuthSupport.USER_ATTR) as? WebUser
        modelAndView?.addObject("currentUser", user)
        modelAndView?.addObject("csrfToken", auth.csrfToken(request, response))
        modelAndView?.addObject("nav", request.requestURI)
    }
}
