package tk.vhhg.choredebt.div.sse

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tk.vhhg.choredebt.model.PersonId
import java.io.IOException
import java.time.ZoneOffset

class SseHubTest {

    private val person = PersonId(1)

    @Test
    fun sendDeliversToAllEmittersForTheUser() {
        val hub = SseHub()
        val a = RecordingSseEmitter()
        val b = RecordingSseEmitter()
        hub.register(person, a)
        hub.register(person, b)
        hub.send(person, "snapshot", """{"ok":true}""")
        assertEquals(2, hub.size(person))
        assertTrue(a.chunks.any { it.contains("snapshot") || it.contains("""{"ok":true}""") }, a.chunks.toString())
        assertTrue(b.chunks.any { it.contains("snapshot") || it.contains("""{"ok":true}""") }, b.chunks.toString())
        assertTrue(a.chunks.joinToString().contains("""{"ok":true}"""), a.chunks.toString())
        assertTrue(b.chunks.joinToString().contains("""{"ok":true}"""), b.chunks.toString())
    }

    @Test
    fun sendPerEmitterBuildsPayloadWithThatZone() {
        val hub = SseHub()
        val plus3 = RecordingSseEmitter()
        val minus5 = RecordingSseEmitter()
        hub.register(person, plus3, ZoneOffset.ofHours(3))
        hub.register(person, minus5, ZoneOffset.ofHours(-5))
        hub.send(person, "debts.update") { zone ->
            """{"zone":"${zone.id}"}"""
        }
        assertTrue(plus3.chunks.joinToString().contains("""{"zone":"+03:00"}"""), plus3.chunks.toString())
        assertTrue(minus5.chunks.joinToString().contains("""{"zone":"-05:00"}"""), minus5.chunks.toString())
    }

    @Test
    fun sendToUnknownUserIsNoOp() {
        val hub = SseHub()
        hub.send(PersonId(99), "snapshot", "{}")
        assertEquals(0, hub.size(PersonId(99)))
    }

    @Test
    fun failedSendUnregistersEmitter() {
        val hub = SseHub()
        val ok = RecordingSseEmitter()
        val bad = FailingSseEmitter()
        hub.register(person, ok)
        hub.register(person, bad)
        hub.send(person, "snapshot", "{}")
        assertEquals(1, hub.size(person))
        assertTrue(ok.chunks.isNotEmpty())
    }

    @Test
    fun heartbeatCommentDoesNotCompleteEmitter() {
        val hub = SseHub()
        val emitter = RecordingSseEmitter()
        hub.register(person, emitter)
        hub.heartbeat()
        assertFalse(emitter.completed)
        assertEquals(1, hub.size(person))
        assertTrue(
            emitter.chunks.any { it.contains("ping") || it.contains(":") },
            "heartbeat should send an SSE comment: ${emitter.chunks}",
        )
    }

    @Test
    fun failedHeartbeatUnregistersEmitter() {
        val hub = SseHub()
        hub.register(person, FailingSseEmitter())
        hub.heartbeat()
        assertEquals(0, hub.size(person))
    }
}

private class RecordingSseEmitter : SseEmitter(0L) {
    val chunks = mutableListOf<String>()
    var completed = false

    override fun send(builder: SseEventBuilder) {
        builder.build().forEach { entry ->
            chunks += entry.data.toString()
        }
    }

    override fun complete() {
        completed = true
    }

    override fun completeWithError(ex: Throwable) {
        completed = true
    }
}

private class FailingSseEmitter : SseEmitter(0L) {
    override fun send(builder: SseEventBuilder) {
        throw IOException("broken pipe")
    }
}
