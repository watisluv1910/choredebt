package tk.vhhg.choredebt.div

import divkit.dsl.*
import divkit.dsl.core.expression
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
import tk.vhhg.choredebt.div.page.RegisterPage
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
    ): ResponseEntity<SseEmitter> {
        val (username, userId) = extractUser(authorization)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tokens expired")
        val emitter = SseEmitter(0L)
        sseHub.register(userId, emitter)
        try {
            sseHub.send(userId, "snapshot", cardsFactory.snapshot(userId, username).toJson())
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
        println("${cmd.name}")
        when {
            cmd.name == "lr" -> {
                val username = cmd["username"] ?: throw ResponseStatusException(HttpStatus.I_AM_A_TEAPOT, "null username")
                val password = cmd["password"] ?: throw ResponseStatusException(HttpStatus.I_AM_A_TEAPOT, "null password")
                val groupPassword = cmd["grp"]?.let { it.ifBlank { null } }
                val tokens = if (cmd["lr"] == "r") {
                    authRepository.register(username, password, groupPassword)
                } else {
                    authRepository.login(username, password)
                }
                return divanPatch {
                    val changes: List<Patch.Change>
                    val onAppliedActions: List<Action>
                    if (tokens == null) {
                        val message = if (cmd["lr"] == "r") {
                            Res.registration_generic_error.ru
                        } else {
                            Res.password_incorrect.ru
                        }
                        changes = patchChange(
                            id = "error_placeholder",
                            items = listOf(
                                text(
                                    text = message,
                                    fontSize = 16,
                                    width = matchParentSize(),
                                    textAlignmentHorizontal = center,
                                ).evaluate(
                                    textColor = expression("@{error !: ${DefaultColors.ERROR}}")
                                )
                            )
                        ).asList()
                        onAppliedActions = emptyList()
                    } else {
                        changes = patchChange(
                            id = "nonexistent",
                            items = emptyList(),
                        ).asList()
                        onAppliedActions = listOf(
                            action(
                                logId = "stokens",
                                url = url("choredebt://set-tokens?access=${tokens.first}&refresh=${tokens.second}")
                            )
                        )
                    }
                    patch(
                        changes = changes,
                        onAppliedActions = onAppliedActions,
                    )
                }.json
            }
            else -> return divanPatch { patch(changes = listOf()) }.json.also(::println)
        }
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
