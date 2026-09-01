package tk.vhhg.choredebt.div

import divkit.dsl.*
import divkit.dsl.scope.DivScope
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tk.vhhg.choredebt.div.page.NewRegisterPage
import tk.vhhg.choredebt.div.sse.SseHub
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.model.AuthResult
import tools.jackson.databind.json.JsonMapper

@RestController
class DivController(
    private val authRepository: AuthRepository,
    private val sseHub: SseHub,
    private val cardsFactory: DebtsCardFactory,
) {

    @GetMapping("/div/auth")
    fun authDiv(
        @RequestHeader("X-App-Version") appVersion: String
    ): String = card { NewRegisterPage() }.json

    @GetMapping(path = ["/div/sse"], produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun sse(
        @RequestHeader("Authorization") authorization: String?,
        @RequestHeader("X-App-Version") appVersion: String,
        @RequestHeader(value = "X-Timezone", required = false) timezone: String? = null,
    ): ResponseEntity<SseEmitter> {
        val (username, userId) = extractUser(authorization)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tokens expired")
        val zone = parseTimezoneHeader(timezone)
        val emitter = SseEmitter(0L)
        sseHub.register(userId, emitter, zone)
        try {
            sseHub.send(userId, "snapshot", cardsFactory.snapshot(userId, username, zone).toJson())
        } catch (e: Exception) {
            sseHub.unregister(userId, emitter)
            emitter.completeWithError(e)
            throw e
        }
        return ResponseEntity.ok()
            .header("X-Accel-Buffering", "no")
            .contentType(MediaType.TEXT_EVENT_STREAM)
            .body(emitter)
    }

    @PatchMapping("/div")
    fun patch(
        @RequestHeader("Authorization") authHeader: String?,
        @RequestBody body: String,
        @RequestHeader("X-App-Version") appVersion: String,
    ): String {
        println("body $body")
        val cmd = DivCommand(body)
        if (cmd.name != "lr") {
            return divanPatch { patch(changes = listOf()) }.json
        }
        val username = cmd["username"] ?: throw ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "null username"
        )
        val password = cmd["password"] ?: throw ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "null password"
        )
        val groupPassword = cmd["grp"]?.let { it.ifBlank { null } }
        val result: AuthResult = when (cmd["lr"]) {
            "r" -> authRepository.register(username, password, groupPassword)
            "s" -> {
                val grp = groupPassword
                    ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "null grp")
                authRepository.restorePassword(username, password, grp)
            }
            else -> authRepository.login(username, password)
        }
        val errorText = when (result) {
            AuthResult.GroupCodeIncorrect -> Res.group_code_incorrect_auth.ru
            AuthResult.InvalidUsername -> Res.invalid_username.ru
            AuthResult.PasswordIncorrect -> Res.password_incorrect.ru
            is AuthResult.Success -> null
            AuthResult.UsernameDoesNotExist -> Res.username_does_not_exist_auth.ru
            AuthResult.UsernameTaken -> Res.username_taken.ru
        }
        return divanPatch {
            val changes = patchChange(
                id = "nonexistent",
                items = emptyList()
            ).asList()
            val onAppliedActions = (result as? AuthResult.Success)?.let {
                val (a, r) = result.tokens
                action(
                    logId = "stokens",
                    url = url("choredebt://set-tokens?access=$a&refresh=$r")
                ).asList()
            } ?: errorText?.let { msg ->
                action(
                    logId = "show_error",
                    url = url("choredebt://notify?message=$msg")
                ).asList()
            }
            patch(
                changes = changes,
                onAppliedActions = onAppliedActions,
            )
        }.json
    }

    private fun extractUser(authHeader: String?): Pair<String, PersonId>? = authHeader
        ?.split(" ")
        ?.let { parts -> if (parts[0] == "Bearer") parts.getOrNull(1) else null }
        ?.let { bearer -> authRepository.extractUsernameAndPersonId(bearer) }

    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)

    private fun card(div: DivScope.() -> Div) = divan {
        data(
            logId = "scaffold",
            div = div()
        )
    }
}
