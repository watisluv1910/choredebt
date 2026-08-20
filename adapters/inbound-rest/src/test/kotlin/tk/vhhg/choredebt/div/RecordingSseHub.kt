package tk.vhhg.choredebt.div

import tk.vhhg.choredebt.div.sse.SseHub
import tk.vhhg.choredebt.model.PersonId

internal class RecordingSseHub : SseHub() {
    val sent = mutableListOf<Triple<PersonId, String, String>>()

    override fun send(personId: PersonId, eventName: String, dataJson: String) {
        sent += Triple(personId, eventName, dataJson)
        super.send(personId, eventName, dataJson)
    }
}
