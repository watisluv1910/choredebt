package tk.vhhg.choredebt.rest

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.port.AuthRepository
import io.github.oshai.kotlinlogging.KotlinLogging

/**
 * Expose the JSON authentication API under `/auth`.
 *
 * Endpoints:
 *
 * - `POST /auth/login`
 * - `POST /auth/register`
 * - `POST /auth/restore`
 * - `POST /auth/refresh`
 *
 */
@RestController
@RequestMapping("/auth")
class AuthController(
    private val authRepo: AuthRepository
) {

    private val log = KotlinLogging.logger {}

    /**
     * Authenticate with username and password.
     *
     * Serves `POST /auth/login`. [AuthResult.Success] becomes
     * [AuthResponse]. [AuthResult.Unavailable] is `503 Service Unavailable`;
     * any other result is `401 Unauthorized`.
     *
     * @param request username and password.
     *
     * @return access and refresh tokens.
     */
    @PostMapping("/login")
    fun login(@RequestBody request: LoginRequest): AuthResponse {
        val result = authRepo.login(request.username, request.password)
        (result as? AuthResult.Success)?.tokens?.let {
            log.info(AppMarkers.AUTH) { "rest login ok" }
            return AuthResponse(
                it.first,
                it.second
            )
        }
        log.warn(AppMarkers.AUTH) { "rest login failed ${result::class.simpleName}" }
        requireProvider(result)
        throw ResponseStatusException(
            HttpStatus.UNAUTHORIZED,
            "Invalid username or password"
        )
    }

    /**
     * Create an account.
     *
     * Serves `POST /auth/register`. [AuthResult.Success] becomes
     * [AuthResponse]. [AuthResult.InvalidUsername] and
     * [AuthResult.PasswordTooWeak] are `400 Bad Request`,
     * [AuthResult.Unavailable] is `503 Service Unavailable`; every other
     * failure is `401 Unauthorized`.
     *
     * @param request username and password.
     *
     * @return access and refresh tokens.
     */
    @PostMapping("/register")
    fun register(@RequestBody request: RegisterRequest): AuthResponse {
        val result = authRepo.register(request.username, request.password)
        (result as? AuthResult.Success)?.tokens?.let {
            log.info(AppMarkers.AUTH) { "rest register ok" }
            return AuthResponse(
                it.first,
                it.second
            )
        }
        log.warn(AppMarkers.AUTH) { "rest register failed ${result::class.simpleName}" }
        if (result == AuthResult.InvalidUsername) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid username"
            )
        }
        if (result == AuthResult.PasswordTooWeak) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Password is too weak"
            )
        }
        requireProvider(result)
        throw ResponseStatusException(
            HttpStatus.UNAUTHORIZED,
            "Invalid username or password"
        )
    }

    /**
     * Mail a password-reset link.
     *
     * Serves `POST /auth/restore` and always answers `202 Accepted`, so the
     * response does not reveal which accounts exist.
     *
     * @param request username.
     */
    @PostMapping("/restore")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun restore(@RequestBody request: RestoreRequest) {
        authRepo.requestPasswordReset(request.username)
    }

    /**
     * Exchange a refresh token for a new pair.
     *
     * Serves `POST /auth/refresh`. A missing or rejected token is
     * `400 Bad Request`; [AuthResult.Unavailable] is `503 Service Unavailable`
     * and the client may try the same token again.
     *
     * @param request current refresh token.
     *
     * @return new access and refresh tokens.
     */
    @PostMapping("/refresh")
    fun refresh(@RequestBody request: RefreshRequest): AuthResponse {
        val result = authRepo.refresh(request.refreshToken)
        (result as? AuthResult.Success)?.tokens?.let {
            log.info(AppMarkers.AUTH) { "rest refresh ok" }
            return AuthResponse(it.first, it.second)
        }
        log.warn(AppMarkers.AUTH) { "rest refresh failed" }
        requireProvider(result)
        throw ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "Invalid refresh token"
        )
    }

    private fun requireProvider(result: AuthResult) {
        if (result == AuthResult.Unavailable) {
            throw ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Identity provider is unavailable"
            )
        }
    }
}
