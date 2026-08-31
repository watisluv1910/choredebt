package tk.vhhg.choredebt.div

import tk.vhhg.choredebt.div.sse.SseHub
import tk.vhhg.choredebt.model.PersonId
import java.time.ZoneOffset

internal class RecordingSseHub : SseHub() {
    val sent = mutableListOf<Triple<PersonId, String, String>>()

    override fun send(personId: PersonId, eventName: String, dataJson: String) {
        sent += Triple(personId, eventName, dataJson)
        super.send(personId, eventName, dataJson)
    }

    override fun send(personId: PersonId, eventName: String, dataJson: (ZoneOffset) -> String) {
        // Capture per-zone payloads the same way a real hub would deliver them.
        // When no emitter is registered, still record one UTC payload so tests can assert fan-out.
        if (size(personId) == 0) {
            sent += Triple(personId, eventName, dataJson(ZoneOffset.UTC))
            return
        }
        super.send(personId, eventName) { zone ->
            val json = dataJson(zone)
            sent += Triple(personId, eventName, json)
            json
        }
    }
}
