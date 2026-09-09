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
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.LogContext
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.model.AuthResult
import tools.jackson.databind.json.JsonMapper
import io.github.oshai.kotlinlogging.KotlinLogging

/**
 * Serve DivKit auth card, token patch, and SSE bootstrap for the native client.
 *
 * Endpoints:
 *
 * - `GET /div/auth` – unauthenticated register / login / restore card
 * - `PATCH /div` – login / register / restore via [DivCommand] `lr`
 * - `GET /div/sse` – `text/event-stream`; first event name is `snapshot`
 *
 * Clients send required `X-App-Version` on every call. `GET /div/sse` also accepts
 * optional `X-Timezone` ([tk.vhhg.choredebt.div.parseTimezoneHeader]).
 *
 */
@RestController
class DivController(
    private val authRepository: AuthRepository,
    private val sseHub: SseHub,
    private val cardsFactory: DebtsCardFactory,
) {
    private val log = KotlinLogging.logger {}

    /**
     * Serve the unauthenticated auth flow card.
     *
     * Serves `GET /div/auth`. The card is [NewRegisterPage]
     * (register, login, restore states).
     *
     * @param appVersion required `X-App-Version` header.
     *
     * @return DivKit JSON for the auth screen.
     */
    @GetMapping("/div/auth")
    fun authDiv(
        @RequestHeader("X-App-Version") appVersion: String
    ): String = card { NewRegisterPage() }.json.also {
        log.debug(AppMarkers.AUTH) { "div GET /div/auth" }
    }

    /**
     * Open an SSE stream and immediately send event `snapshot`.
     *
     * Serves `GET /div/sse`. Requires `Authorization: Bearer`.
     * Expired or missing tokens are `401`. The response sets
     * `X-Accel-Buffering: no` so proxies do not buffer the stream.
     * Timezone-sensitive history in the snapshot uses `X-Timezone` when present.
     *
     * @param authorization optional `Authorization` header.
     * @param appVersion    required `X-App-Version` header.
     * @param timezone      optional `X-Timezone` offset (invalid values fall back to UTC).
     *
     * @return the live [SseEmitter] body.
     */
    @GetMapping(path = ["/div/sse"], produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun sse(
        @RequestHeader("Authorization") authorization: String?,
        @RequestHeader("X-App-Version") appVersion: String,
        @RequestHeader(value = "X-Timezone", required = false) timezone: String? = null,
    ): ResponseEntity<SseEmitter> {
        val (username, userId) = extractUser(authorization)
            ?: run {
                log.warn(AppMarkers.AUTH) { "div sse unauthorized" }
                throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tokens expired")
            }
        log.debug(AppMarkers.LIVE) { "div GET /div/sse" }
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

    /**
     * Apply a DivKit download patch.
     *
     * Serves `PATCH /div`. Only command name `lr` is handled; any other name
     * returns an empty patch. `lr` query part `r` registers, `s` restores
     * (group code required), anything else logs in.
     *
     * - Success: `onAppliedActions` with `choredebt://set-tokens?access=&refresh=`
     * - Failure: `choredebt://notify?message=` with a [Res] string
     *
     * @param authHeader unused for `lr` (auth is in the command body).
     * @param body       [DivCommand] path string.
     * @param appVersion required `X-App-Version` header.
     *
     * @return DivKit patch JSON.
     */
    @PatchMapping("/div")
    fun patch(
        @RequestHeader("Authorization") authHeader: String?,
        @RequestBody body: String,
        @RequestHeader("X-App-Version") appVersion: String,
    ): String {
        val cmd = DivCommand(body)
        if (cmd.name != "lr") {
            log.debug(AppMarkers.LIVE) { "div patch name=${cmd.name}" }
            return divanPatch { patch(changes = listOf()) }.json
        }
        val kind = when (cmd["lr"]) {
            "r" -> "register"
            "s" -> "restore"
            else -> "login"
        }
        log.debug(AppMarkers.AUTH) { "div patch lr=$kind" }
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
        if (result is AuthResult.Success) {
            log.info(AppMarkers.AUTH) { "div auth ok kind=$kind" }
        } else {
            log.warn(AppMarkers.AUTH) { "div auth failed kind=$kind result=${result::class.simpleName}" }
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
                    url = divUrl("choredebt://set-tokens?access=$a&refresh=$r")
                ).asList()
            } ?: errorText?.let { msg ->
                action(
                    logId = "show_error",
                    url = divUrl("choredebt://notify?message=$msg")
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
        ?.also { (_, personId) -> LogContext.setPerson(personId) }

    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)

    private fun card(div: DivScope.() -> Div) = divan {
        data(
            logId = "scaffold",
            div = div()
        )
    }
}
