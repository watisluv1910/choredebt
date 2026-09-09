package tk.vhhg.choredebt.rest

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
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
     * [AuthResponse]. Any other result is `401 Unauthorized`.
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
        throw ResponseStatusException(
            HttpStatus.UNAUTHORIZED,
            "Invalid username or password"
        )
    }

    /**
     * Create an account.
     *
     * Serves `POST /auth/register`. [AuthResult.Success] becomes
     * [AuthResponse]. [AuthResult.InvalidUsername] is
     * `400 Bad Request`; every other failure is `401 Unauthorized`.
     *
     * @param request username, password, and optional group join code.
     *
     * @return access and refresh tokens.
     */
    @PostMapping("/register")
    fun register(@RequestBody request: RegisterRequest): AuthResponse {
        val result = authRepo.register(request.username, request.password, request.groupPassword)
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
        throw ResponseStatusException(
            HttpStatus.UNAUTHORIZED,
            "Invalid username or password"
        )
    }

    /**
     * Set a new password when the group code is known.
     *
     * Serves `POST /auth/restore`. [AuthResult.Success] becomes
     * [AuthResponse]. Any other result is `401 Unauthorized`.
     *
     * @param request username, new password, and group code.
     *
     * @return access and refresh tokens.
     */
    @PostMapping("/restore")
    fun restore(@RequestBody request: RestoreRequest): AuthResponse {
        val result = authRepo.restorePassword(
            request.username,
            request.password,
            request.groupPassword,
        )
        (result as? AuthResult.Success)?.tokens?.let {
            log.info(AppMarkers.AUTH) { "rest restore ok" }
            return AuthResponse(it.first, it.second)
        }
        log.warn(AppMarkers.AUTH) { "rest restore failed ${result::class.simpleName}" }
        throw ResponseStatusException(
            HttpStatus.UNAUTHORIZED,
            "Restore failed",
        )
    }

    /**
     * Exchange a refresh token for a new pair.
     *
     * Serves `POST /auth/refresh`. A missing or rejected token is
     * `400 Bad Request`.
     *
     * @param request current refresh token.
     *
     * @return new access and refresh tokens.
     */
    @PostMapping("/refresh")
    fun refresh(@RequestBody request: RefreshRequest): AuthResponse {
        val tokens: Pair<String, String>? = authRepo.refresh(request.refreshToken)
        tokens?.let {
            log.info(AppMarkers.AUTH) { "rest refresh ok" }
            return AuthResponse(tokens.first, tokens.second)
        }
        log.warn(AppMarkers.AUTH) { "rest refresh failed" }
        throw ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "Invalid refresh token"
        )
    }
}