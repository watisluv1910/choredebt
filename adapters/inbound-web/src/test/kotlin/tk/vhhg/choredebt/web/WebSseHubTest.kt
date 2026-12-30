package tk.vhhg.choredebt.web

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tk.vhhg.choredebt.model.PersonId
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WebSseHubTest {

    private val person = PersonId(1)

    @Test
    fun heartbeatKeepsLiveConnectionsAndDropsBrokenOnes() {
        val hub = WebSseHub()
        val live = RecordingEmitter()
        hub.register(person, live)
        hub.register(person, BrokenEmitter())

        hub.heartbeat()

        assertEquals(1, hub.size(person))
        assertTrue(live.chunks.joinToString("").contains("ping"), live.chunks.toString())
    }

    @Test
    fun failedSendUnregistersOnlyThatEmitter() {
        val hub = WebSseHub()
        val live = RecordingEmitter()
        hub.register(person, BrokenEmitter())
        hub.register(person, live)

        hub.send(person, "debts")

        assertEquals(1, hub.size(person))
        assertTrue(live.chunks.joinToString("").contains("debts"), live.chunks.toString())
    }

    @Test
    fun personWithoutConnectionsIsForgotten() {
        val hub = WebSseHub()
        hub.register(person, BrokenEmitter())
        hub.heartbeat()
        assertEquals(0, hub.size(person))
        hub.send(person, "chores")
        assertEquals(0, hub.size(person))
    }
}

private class RecordingEmitter : SseEmitter(0L) {
    val chunks = mutableListOf<String>()

    override fun send(builder: SseEventBuilder) {
        builder.build().forEach { chunks += it.data.toString() }
    }
}

private class BrokenEmitter : SseEmitter(0L) {
    override fun send(builder: SseEventBuilder) {
        throw IOException("broken pipe")
    }
}
