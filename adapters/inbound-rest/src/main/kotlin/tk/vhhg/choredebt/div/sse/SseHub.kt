package tk.vhhg.choredebt.div.sse

import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.PersonId
import io.github.oshai.kotlinlogging.KotlinLogging
import java.io.IOException
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * In-memory registry of `GET /div/sse` emitters keyed by person.
 *
 * Event names used by callers:
 *
 * - `snapshot`
 * - `debts.update`
 * - `profile.update`
 *
 * Each emitter stores the `X-Timezone` offset so history JSON can be rendered per connection.
 * A scheduled heartbeat sends an SSE comment `ping` every 15 seconds.
 */
@Component
class SseHub {

    private val log = KotlinLogging.logger {}

    private val emitters = ConcurrentHashMap<PersonId, CopyOnWriteArrayList<RegisteredEmitter>>()

    /**
     * Tracks `emitter` for `personId` until completion, timeout, or error.
     *
     * @param personId authenticated viewer
     * @param emitter Spring SSE emitter
     * @param zone offset from `X-Timezone`, used when sending zone-dependent JSON
     */
    fun register(
        personId: PersonId,
        emitter: SseEmitter,
        zone: ZoneOffset = ZoneOffset.UTC,
    ) {
        val registered = RegisteredEmitter(emitter, zone)
        emitters.compute(personId) { _, list -> (list ?: CopyOnWriteArrayList()).apply { add(registered) } }
        log.debug(AppMarkers.LIVE) { "sse subscribe person=${personId.value} connections=${size(personId)}" }
        emitter.onCompletion { unregister(personId, emitter) }
        emitter.onTimeout { unregister(personId, emitter) }
        emitter.onError { unregister(personId, emitter) }
    }

    /**
     * Drops `emitter` for `personId`, removing the person entry when empty.
     *
     * @param personId authenticated viewer
     * @param emitter instance previously passed to [register]
     */
    fun unregister(personId: PersonId, emitter: SseEmitter) {
        emitters.computeIfPresent(personId) { _, list ->
            list.removeIf { it.emitter === emitter }
            list.ifEmpty { null }
        }
    }

    /**
     * Sends `eventName` with the same JSON to every emitter for `personId`.
     *
     * @param personId recipient
     * @param eventName SSE `event:` field
     * @param dataJson JSON `data:` payload
     */
    fun send(personId: PersonId, eventName: String, dataJson: String) {
        deliver(personId, eventName) { dataJson }
    }

    /**
     * Sends `eventName`, building JSON with each emitter's stored [ZoneOffset].
     *
     * @param personId recipient
     * @param eventName SSE `event:` field
     * @param dataJson factory that receives the connection timezone
     */
    fun send(personId: PersonId, eventName: String, dataJson: (ZoneOffset) -> String) {
        deliver(personId, eventName, dataJson)
    }

    /**
     * Number of live emitters for `personId`.
     *
     * @param personId viewer
     *
     * @return connection count, or `0`
     */
    fun size(personId: PersonId): Int = emitters[personId]?.size ?: 0

    /**
     * Writes an SSE comment `ping` to every emitter; IO failures unregister the connection.
     */
    @Scheduled(fixedRate = 15_000)
    fun heartbeat() {
        for ((personId, list) in emitters) {
            for (registered in list) {
                try {
                    registered.emitter.send(SseEmitter.event().comment("ping"))
                } catch (_: IOException) {
                    unregister(personId, registered.emitter)
                } catch (_: IllegalStateException) {
                    unregister(personId, registered.emitter)
                }
            }
        }
    }

    private fun deliver(
        personId: PersonId,
        eventName: String,
        dataJson: (ZoneOffset) -> String,
    ) {
        val list = emitters[personId] ?: return
        for (registered in list) {
            try {
                registered.emitter.send(
                    SseEmitter.event().name(eventName).data(dataJson(registered.zone)),
                )
            } catch (_: IOException) {
                unregister(personId, registered.emitter)
            } catch (_: IllegalStateException) {
                unregister(personId, registered.emitter)
            }
        }
    }

    private data class RegisteredEmitter(
        val emitter: SseEmitter,
        val zone: ZoneOffset,
    )
}
