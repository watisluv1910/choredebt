package tk.vhhg.choredebt.rest

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.port.AuthRepository

@RestController
@RequestMapping("/auth")
class AuthController(
    private val authRepo: AuthRepository
) {
    @PostMapping("/login")
    fun login(@RequestBody request: LoginRequest): AuthResponse {
        val tokens: Pair<String, String>? = authRepo.login(request.username, request.password)
        tokens?.let { return AuthResponse(tokens.first, tokens.second) }
        throw ResponseStatusException(
            HttpStatus.UNAUTHORIZED,
            "Invalid username or password"
        )
    }
    @PostMapping("/register")
    fun register(@RequestBody request: RegisterRequest): AuthResponse {
        val tokens: Pair<String, String>? = authRepo.register(request.username, request.password, request.groupPassword)
        tokens?.let { return AuthResponse(tokens.first, tokens.second) }
        throw ResponseStatusException(
            HttpStatus.UNAUTHORIZED,
            "Invalid username or password"
        )
    }
    @PostMapping("/refresh")
    fun refresh(@RequestBody request: RefreshRequest): AuthResponse {
        val tokens: Pair<String, String>? = authRepo.refresh(request.refreshToken)
        tokens?.let { return AuthResponse(tokens.first, tokens.second) }
        throw ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "Invalid refresh token"
        )
    }
}