package tk.vhhg.choredebt.div.sse

import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tk.vhhg.choredebt.model.PersonId
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@Component
class SseHub {
    private val emitters = ConcurrentHashMap<PersonId, CopyOnWriteArrayList<SseEmitter>>()

    fun register(personId: PersonId, emitter: SseEmitter) {
        emitters.getOrPut(personId) { CopyOnWriteArrayList() }.add(emitter)
        emitter.onCompletion { unregister(personId, emitter) }
        emitter.onTimeout { unregister(personId, emitter) }
        emitter.onError { unregister(personId, emitter) }
    }

    fun unregister(personId: PersonId, emitter: SseEmitter) {
        emitters[personId]?.remove(emitter)
        if (emitters[personId]?.isEmpty() == true) {
            emitters.remove(personId)
        }
    }

    fun send(personId: PersonId, eventName: String, dataJson: String) {
        val list = emitters[personId] ?: return
        for (emitter in list) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(dataJson))
            } catch (_: IOException) {
                unregister(personId, emitter)
            } catch (_: IllegalStateException) {
                unregister(personId, emitter)
            }
        }
    }

    fun size(personId: PersonId): Int = emitters[personId]?.size ?: 0

    @Scheduled(fixedRate = 15_000)
    fun heartbeat() {
        for ((personId, list) in emitters) {
            for (emitter in list) {
                try {
                    emitter.send(SseEmitter.event().comment("ping"))
                } catch (_: IOException) {
                    unregister(personId, emitter)
                } catch (_: IllegalStateException) {
                    unregister(personId, emitter)
                }
            }
        }
    }
}
