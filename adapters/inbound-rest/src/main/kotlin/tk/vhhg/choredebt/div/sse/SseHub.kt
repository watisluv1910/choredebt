package tk.vhhg.choredebt.div.sse

import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tk.vhhg.choredebt.model.PersonId
import java.io.IOException
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@Component
class SseHub {
    private val emitters = ConcurrentHashMap<PersonId, CopyOnWriteArrayList<RegisteredEmitter>>()

    fun register(
        personId: PersonId,
        emitter: SseEmitter,
        zone: ZoneOffset = ZoneOffset.UTC,
    ) {
        val registered = RegisteredEmitter(emitter, zone)
        emitters.getOrPut(personId) { CopyOnWriteArrayList() }.add(registered)
        emitter.onCompletion { unregister(personId, emitter) }
        emitter.onTimeout { unregister(personId, emitter) }
        emitter.onError { unregister(personId, emitter) }
    }

    fun unregister(personId: PersonId, emitter: SseEmitter) {
        emitters[personId]?.removeIf { it.emitter === emitter }
        if (emitters[personId]?.isEmpty() == true) {
            emitters.remove(personId)
        }
    }

    fun send(personId: PersonId, eventName: String, dataJson: String) {
        deliver(personId, eventName) { dataJson }
    }

    open fun send(personId: PersonId, eventName: String, dataJson: (ZoneOffset) -> String) {
        deliver(personId, eventName, dataJson)
    }

    fun size(personId: PersonId): Int = emitters[personId]?.size ?: 0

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
