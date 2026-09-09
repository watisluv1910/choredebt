package tk.vhhg.choredebt.web

import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.servlet.mvc.support.RedirectAttributes
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.port.AuthRepository
import jakarta.servlet.http.HttpServletResponse
import io.github.oshai.kotlinlogging.KotlinLogging

/**
 * Login, register, restore-password, and logout pages.
 *
 * Owns `GET /`, `GET /register`, `GET /restore`,
 * `POST /login`, `POST /register`, `POST /restore`,
 * and `POST /logout`.
 * Signed-in visitors on the GET pages are redirected to `/app/debts`.
 *
 */
@Controller
class AuthPageController(
    private val authRepository: AuthRepository,
    private val auth: WebAuthSupport,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Show the login form, or redirect when already signed in.
     *
     * Serves `GET /`. Sets model `mode` to `login`.
     *
     * @param user current browser user, or `null` when anonymous.
     * @param model Thymeleaf model.
     *
     * @return template `auth`, or a redirect to `/app/debts`.
     */
    @GetMapping("/")
    fun root(user: WebUser?, model: Model): String {
        if (user != null) return "redirect:/app/debts"
        model.addAttribute("mode", "login")
        return "auth"
    }

    /**
     * Show the registration form, or redirect when already signed in.
     *
     * Serves `GET /register`. Sets model `mode` to `register`.
     *
     * @param user current browser user, or `null` when anonymous.
     * @param model Thymeleaf model.
     *
     * @return template `auth`, or a redirect to `/app/debts`.
     */
    @GetMapping("/register")
    fun register(user: WebUser?, model: Model): String {
        if (user != null) return "redirect:/app/debts"
        model.addAttribute("mode", "register")
        return "auth"
    }

    /**
     * Show the restore-password form, or redirect when already signed in.
     *
     * Serves `GET /restore`. Sets model `mode` to `restore`.
     *
     * @param user current browser user, or `null` when anonymous.
     * @param model Thymeleaf model.
     *
     * @return template `auth`, or a redirect to `/app/debts`.
     */
    @GetMapping("/restore")
    fun restore(user: WebUser?, model: Model): String {
        if (user != null) return "redirect:/app/debts"
        model.addAttribute("mode", "restore")
        return "auth"
    }

    /**
     * Sign in with username and password.
     *
     * Serves `POST /login`. On success writes session cookies via
     * [writeTokens][WebAuthSupport.writeTokens] and redirects to
     * `/app/debts`. On failure flashes `error` and redirects to
     * `/`.
     *
     * @param username login name.
     * @param password plaintext password.
     * @param response HTTP response used to set cookies.
     * @param redirect flash attributes for the error message.
     *
     * @return redirect to `/app/debts` or `/`.
     */
    @PostMapping("/login")
    fun login(
        @RequestParam username: String,
        @RequestParam password: String,
        response: HttpServletResponse,
        redirect: RedirectAttributes,
    ): String = handleAuth(authRepository.login(username, password), response, redirect, "/")

    /**
     * Register a new account, optionally joining a group by code.
     *
     * Serves `POST /register`. A blank `groupPassword` is treated
     * as absent. On success writes session cookies and redirects to
     * `/app/debts`. On failure flashes `error` and redirects to
     * `/register`.
     *
     * @param username requested login name.
     * @param password plaintext password.
     * @param groupPassword optional group join code.
     * @param response HTTP response used to set cookies.
     * @param redirect flash attributes for the error message.
     *
     * @return redirect to `/app/debts` or `/register`.
     */
    @PostMapping("/register")
    fun doRegister(
        @RequestParam username: String,
        @RequestParam password: String,
        @RequestParam(required = false) groupPassword: String?,
        response: HttpServletResponse,
        redirect: RedirectAttributes,
    ): String = handleAuth(
        authRepository.register(username, password, groupPassword?.ifBlank { null }),
        response,
        redirect,
        "/register",
    )

    /**
     * Reset a password using the group code.
     *
     * Serves `POST /restore`. On success writes session cookies and
     * redirects to `/app/debts`. On failure flashes `error` and
     * redirects to `/restore`.
     *
     * @param username existing login name.
     * @param password new plaintext password.
     * @param groupPassword group code required to restore.
     * @param response HTTP response used to set cookies.
     * @param redirect flash attributes for the error message.
     *
     * @return redirect to `/app/debts` or `/restore`.
     */
    @PostMapping("/restore")
    fun doRestore(
        @RequestParam username: String,
        @RequestParam password: String,
        @RequestParam groupPassword: String,
        response: HttpServletResponse,
        redirect: RedirectAttributes,
    ): String = handleAuth(
        authRepository.restorePassword(username, password, groupPassword),
        response,
        redirect,
        "/restore",
    )

    /**
     * Clear session cookies and return to the login page.
     *
     * Serves `POST /logout`.
     *
     * @param response HTTP response used to expire cookies.
     *
     * @return redirect to `/`.
     */
    @PostMapping("/logout")
    fun logout(response: HttpServletResponse): String {
        log.info(AppMarkers.AUTH) { "web logout" }
        auth.clear(response)
        return "redirect:/"
    }

    private fun handleAuth(
        result: AuthResult,
        response: HttpServletResponse,
        redirect: RedirectAttributes,
        errorPath: String,
    ): String {
        val success = result as? AuthResult.Success
        if (success == null) {
            log.warn(AppMarkers.AUTH) { "web auth failed ${result::class.simpleName}" }
            redirect.addFlashAttribute("error", authError(result))
            return "redirect:$errorPath"
        }
        log.info(AppMarkers.AUTH) { "web auth ok" }
        auth.writeTokens(response, success.tokens.first, success.tokens.second)
        return "redirect:/app/debts"
    }

    private fun authError(result: AuthResult): String = when (result) {
        AuthResult.InvalidUsername -> "Некорректное имя пользователя"
        AuthResult.UsernameTaken -> "Имя пользователя занято"
        AuthResult.UsernameDoesNotExist -> "Пользователь не найден"
        AuthResult.PasswordIncorrect -> "Неверный пароль"
        AuthResult.GroupCodeIncorrect -> "Неверный код группы"
        is AuthResult.Success -> ""
    }
}
