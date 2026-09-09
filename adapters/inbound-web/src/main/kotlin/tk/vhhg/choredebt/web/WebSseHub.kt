package tk.vhhg.choredebt.web

import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import io.github.oshai.kotlinlogging.KotlinLogging
import tk.vhhg.choredebt.port.GroupChoresChangedPort
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.service.GetGroupService
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * In-memory registry of Server-Sent Events emitters keyed by person.
 *
 * [events][DebtsPageController.events] registers emitters.
 * [WebLiveUpdateListener] pushes `debts` and `chores` events
 * to every member of a changed group. Failed sends unregister the emitter.
 *
 */
@Component
class WebSseHub {

    private val log = KotlinLogging.logger {}

    private val emitters = ConcurrentHashMap<PersonId, CopyOnWriteArrayList<SseEmitter>>()

    /**
     * Track an emitter until it completes, times out, or errors.
     *
     * @param personId signed-in person who owns the browser tab.
     * @param emitter SSE connection with no container timeout (see [DebtsPageController.events]).
     */
    fun register(personId: PersonId, emitter: SseEmitter) {
        emitters.getOrPut(personId) { CopyOnWriteArrayList() }.add(emitter)
        log.debug(AppMarkers.LIVE) { "sse subscribe person=${personId.value}" }
        emitter.onCompletion { unregister(personId, emitter) }
        emitter.onTimeout { unregister(personId, emitter) }
        emitter.onError { unregister(personId, emitter) }
    }

    /**
     * Send a named SSE event to every emitter registered for `personId`.
     *
     * Both the event name and data payload are `event`.
     * [IOException] and [IllegalStateException] drop that emitter.
     *
     * @param personId recipient.
     * @param event event name, typically `debts` or `chores`.
     */
    fun send(personId: PersonId, event: String) {
        val list = emitters[personId] ?: return
        for (emitter in list) {
            try {
                emitter.send(SseEmitter.event().name(event).data(event))
            } catch (_: IOException) {
                unregister(personId, emitter)
            } catch (_: IllegalStateException) {
                unregister(personId, emitter)
            }
        }
    }

    private fun unregister(personId: PersonId, emitter: SseEmitter) {
        emitters[personId]?.remove(emitter)
    }
}

/**
 * Forwards group debt and chore change notifications to [WebSseHub].
 *
 * Implements [GroupDebtsChangedPort] and [GroupChoresChangedPort].
 * Each group member receives an SSE event named `debts` or `chores`.
 *
 */
@Component
class WebLiveUpdateListener(
    private val getGroupService: GetGroupService,
    private val hub: WebSseHub,
) : GroupDebtsChangedPort, GroupChoresChangedPort {

    /**
     * Notify every member of `groupId` with a `debts` SSE event.
     *
     * @param groupId group whose balances changed.
     */
    override fun onGroupDebtsChanged(groupId: GroupId) {
        getGroupService(groupId).forEach { hub.send(it.id, "debts") }
    }

    /**
     * Notify every member of `groupId` with a `chores` SSE event.
     *
     * @param groupId group whose chore board changed.
     */
    override fun onGroupChoresChanged(groupId: GroupId) {
        getGroupService(groupId).forEach { hub.send(it.id, "chores") }
    }
}
