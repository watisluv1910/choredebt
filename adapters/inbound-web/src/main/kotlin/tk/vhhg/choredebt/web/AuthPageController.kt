package tk.vhhg.choredebt.web

import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.port.BrowserLoginPort
import tk.vhhg.choredebt.service.AppProperties

/** Why a login did not succeed; `parameter` travels in the redirect query. */
internal enum class LoginError(val parameter: String, val text: String) {
    EXPIRED("expired", "Вход не завершён. Попробуйте ещё раз"),
    USERNAME_TAKEN(
        "username-taken",
        "Имя пользователя занято аккаунтом, который ещё не перенесён. Обратитесь к администратору",
    ),
    UNAVAILABLE("unavailable", "Сервис входа недоступен. Попробуйте позже"),
    ;

    companion object {
        fun parse(parameter: String?): LoginError? = entries.firstOrNull { it.parameter == parameter }

        fun of(result: AuthResult): LoginError = when (result) {
            AuthResult.UsernameTaken -> USERNAME_TAKEN
            AuthResult.Unavailable -> UNAVAILABLE
            else -> EXPIRED
        }
    }
}

/**
 * Landing page, login through the identity provider, and logout.
 *
 * Owns `GET /`, `GET /login`, `GET /register`, `GET /login/callback`,
 * and `POST /logout`. Passwords are typed only on the provider's pages.
 * Signed-in visitors on the GET pages are redirected into the app.
 *
 */
@Controller
class AuthPageController(
    private val browserLogin: BrowserLoginPort,
    private val auth: WebAuthSupport,
    private val appProperties: AppProperties,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Show the landing page, or redirect when already signed in.
     *
     * Serves `GET /`.
     *
     * @param user current browser user, or `null` when anonymous.
     * @param error reason the previous login failed (see [LoginError]).
     * @param model Thymeleaf model.
     *
     * @return template `auth`, or a redirect to `/app/debts`.
     */
    @GetMapping("/")
    fun root(user: WebUser?, @RequestParam(required = false) error: String?, model: Model): String {
        if (user != null) return "redirect:${WebAuthSupport.HOME}"
        model.addAttribute("error", LoginError.parse(error)?.text)
        return "auth"
    }

    /**
     * Send the browser to the provider's login form.
     *
     * Serves `GET /login`.
     *
     * @param next page to open afterwards; only app pages and invitations are accepted.
     * @param request incoming request.
     * @param response HTTP response used to keep the login state.
     *
     * @return redirect to the provider, or into the app when already signed in.
     */
    @GetMapping("/login")
    fun login(
        user: WebUser?,
        @RequestParam(required = false) next: String?,
        request: HttpServletRequest,
        response: HttpServletResponse,
    ): String = begin(user, next, registration = false, request, response)

    /**
     * Send the browser to the provider's registration form.
     *
     * Serves `GET /register`.
     *
     * @param next page to open afterwards; only app pages and invitations are accepted.
     * @param request incoming request.
     * @param response HTTP response used to keep the login state.
     *
     * @return redirect to the provider, or into the app when already signed in.
     */
    @GetMapping("/register")
    fun register(
        user: WebUser?,
        @RequestParam(required = false) next: String?,
        request: HttpServletRequest,
        response: HttpServletResponse,
    ): String = begin(user, next, registration = true, request, response)

    /**
     * Finish a login when the provider sends the browser back.
     *
     * Serves `GET /login/callback`. The answer counts only in the browser that
     * started this login. On success writes session cookies and opens the
     * requested page; on failure returns to `/` with an error.
     *
     * @param code one-time code, absent when the provider refused.
     * @param state value generated for this login.
     * @param request incoming request.
     * @param response HTTP response used to set cookies.
     *
     * @return redirect into the app or to `/`.
     */
    @GetMapping(CALLBACK_PATH)
    fun callback(
        @RequestParam(required = false) code: String?,
        @RequestParam(required = false) state: String?,
        request: HttpServletRequest,
        response: HttpServletResponse,
    ): String {
        val login = auth.takeLogin(request, response, state)
        val result = if (login == null || code == null) {
            AuthResult.LoginExpired
        } else {
            browserLogin.complete(code, appProperties.url(CALLBACK_PATH), login)
        }
        if (result !is AuthResult.Success) {
            log.warn(AppMarkers.AUTH) { "web login failed ${result::class.simpleName}" }
            return "redirect:/?error=${LoginError.of(result).parameter}"
        }
        log.info(AppMarkers.AUTH) { "web login ok" }
        auth.writeTokens(response, result.tokens.first, result.tokens.second)
        return "redirect:${auth.takeNext(request, response)}"
    }

    /**
     * End the session here and at the provider, then return to the landing page.
     *
     * Serves `POST /logout`.
     *
     * @param request incoming request.
     * @param response HTTP response used to expire cookies.
     *
     * @return redirect to `/`.
     */
    @PostMapping("/logout")
    fun logout(request: HttpServletRequest, response: HttpServletResponse): String {
        log.info(AppMarkers.AUTH) { "web logout" }
        auth.signOut(request, response)
        return "redirect:/"
    }

    private fun begin(
        user: WebUser?,
        next: String?,
        registration: Boolean,
        request: HttpServletRequest,
        response: HttpServletResponse,
    ): String {
        if (user != null) {
            return "redirect:${next?.takeIf(auth::isNextAllowed) ?: auth.takeNext(request, response)}"
        }
        next?.let { auth.writeNext(response, it) }
        val login = browserLogin.begin(appProperties.url(CALLBACK_PATH), registration)
        auth.writeLogin(response, login)
        log.debug(AppMarkers.AUTH) { "web login started registration=$registration" }
        return "redirect:${login.url}"
    }

    companion object {
        /** Address registered at the provider as the only allowed return point. */
        const val CALLBACK_PATH = "/login/callback"
    }
}
