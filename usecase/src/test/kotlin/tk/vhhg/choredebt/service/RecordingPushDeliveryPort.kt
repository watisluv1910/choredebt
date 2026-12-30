package tk.vhhg.choredebt.service

import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushMessage
import tk.vhhg.choredebt.model.PushSubscription
import tk.vhhg.choredebt.port.PushDeliveryPort

class RecordingPushDeliveryPort : PushDeliveryPort {
    val messages = mutableListOf<Pair<PersonId, PushMessage>>()
    val recipients: List<PersonId> get() = messages.map { it.first }

    override val publicKey = "key"

    override fun accepts(subscription: PushSubscription) = subscription.endpoint.startsWith("https://known")

    override fun deliver(recipients: Collection<PersonId>, message: PushMessage) {
        recipients.forEach { messages += it to message }
    }
}
