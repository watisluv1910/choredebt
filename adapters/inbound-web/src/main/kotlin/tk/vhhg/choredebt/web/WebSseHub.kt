package tk.vhhg.choredebt.web

import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import io.github.oshai.kotlinlogging.KotlinLogging
import tk.vhhg.choredebt.service.GetGroupService
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * In-memory registry of Server-Sent Events emitters keyed by person.
 *
 * [events][DebtsPageController.events] registers emitters.
 * [WebLiveUpdateListener] pushes `debts`, `chores`, and `members` events
 * to every member of a changed group. Failed sends unregister the emitter.
 * A scheduled heartbeat sends an SSE comment `ping` every 15 seconds, so idle
 * connections survive proxy timeouts and closed tabs are noticed.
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
        emitters.compute(personId) { _, list -> (list ?: CopyOnWriteArrayList()).apply { add(emitter) } }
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
     * @param event event name: `debts`, `chores`, or `members`.
     */
    fun send(personId: PersonId, event: String) {
        val list = emitters[personId] ?: return
        for (emitter in list) {
            deliver(personId, emitter, SseEmitter.event().name(event).data(event))
        }
    }

    /**
     * Number of live emitters for `personId`.
     *
     * @param personId viewer.
     *
     * @return connection count, or `0`.
     */
    fun size(personId: PersonId): Int = emitters[personId]?.size ?: 0

    /**
     * Writes an SSE comment `ping` to every emitter; failures unregister the connection.
     */
    @Scheduled(fixedRate = 15_000)
    fun heartbeat() {
        for ((personId, list) in emitters) {
            for (emitter in list) {
                deliver(personId, emitter, SseEmitter.event().comment("ping"))
            }
        }
    }

    private fun deliver(personId: PersonId, emitter: SseEmitter, event: SseEmitter.SseEventBuilder) {
        try {
            emitter.send(event)
        } catch (_: IOException) {
            unregister(personId, emitter)
        } catch (_: IllegalStateException) {
            unregister(personId, emitter)
        }
    }

    private fun unregister(personId: PersonId, emitter: SseEmitter) {
        emitters.computeIfPresent(personId) { _, list ->
            list.remove(emitter)
            list.ifEmpty { null }
        }
    }
}

/**
 * Forwards group debt, chore, and membership change notifications to [WebSseHub].
 *
 * Not a live-update port bean: the web app applies updates only after
 * Postgres LISTEN so a worker mutation reaches the browser once.
 */
@Component
class WebLiveUpdateListener(
    private val getGroupService: GetGroupService,
    private val hub: WebSseHub,
) {

    /**
     * Notify every member of `groupId` with a `debts` SSE event.
     *
     * @param groupId group whose balances changed.
     */
    fun onGroupDebtsChanged(groupId: GroupId) {
        getGroupService(groupId).forEach { hub.send(it.id, "debts") }
    }

    /**
     * Notify every member of `groupId` with a `chores` SSE event.
     *
     * @param groupId group whose chore board changed.
     */
    fun onGroupChoresChanged(groupId: GroupId) {
        getGroupService(groupId).forEach { hub.send(it.id, "chores") }
    }

    /**
     * Notify every member of `groupId` with a `members` SSE event.
     *
     * @param groupId group whose members or invitation changed.
     */
    fun onGroupMembersChanged(groupId: GroupId) {
        getGroupService(groupId).forEach { hub.send(it.id, "members") }
    }
}
