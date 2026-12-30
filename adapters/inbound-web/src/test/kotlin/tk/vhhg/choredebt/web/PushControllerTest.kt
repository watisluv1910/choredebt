package tk.vhhg.choredebt.web

import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushMessage
import tk.vhhg.choredebt.model.PushSubscription
import tk.vhhg.choredebt.port.PushDeliveryPort
import tk.vhhg.choredebt.port.PushSubscriptionRepository
import tk.vhhg.choredebt.service.SubscribePushService
import tk.vhhg.choredebt.service.UnsubscribePushService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PushControllerTest {

    private val ann = WebUser(PersonId(1), "ann")
    private val devices = InMemorySubscriptions()
    private val push = RecordingPush()
    private val controller = PushController(SubscribePushService(devices, push), UnsubscribePushService(devices))

    @Test
    fun browserIsConfirmedOnceAndRemoved() {
        val endpoint = "https://push.example.com/1"
        assertEquals(204, controller.subscribe(ann, endpoint, "key", "secret", confirm = true).statusCode.value())
        assertEquals(204, controller.subscribe(ann, endpoint, "key", "secret", confirm = false).statusCode.value())
        assertEquals(listOf(PushSubscription(ann.personId, endpoint, "key", "secret")), devices.rows)
        assertEquals(1, push.sent)

        assertEquals(204, controller.unsubscribe(ann, endpoint).statusCode.value())
        assertTrue(devices.rows.isEmpty())
    }

    @Test
    fun unknownPushServiceIsRefused() {
        val answer = controller.subscribe(ann, "http://127.0.0.1/admin", "key", "secret", confirm = true)
        assertEquals(400, answer.statusCode.value())
        assertTrue(devices.rows.isEmpty())
        assertEquals(0, push.sent)
    }
}

private class RecordingPush : PushDeliveryPort {
    var sent = 0

    override val publicKey = "key"
    override fun accepts(subscription: PushSubscription) = subscription.endpoint.startsWith("https://push.example.com/")
    override fun deliver(recipients: Collection<PersonId>, message: PushMessage) {
        sent++
    }
}

private class InMemorySubscriptions : PushSubscriptionRepository {
    val rows = mutableListOf<PushSubscription>()

    override fun save(subscription: PushSubscription) {
        remove(subscription.endpoint)
        rows += subscription
    }

    override fun remove(endpoint: String) {
        rows.removeAll { it.endpoint == endpoint }
    }

    override fun list(people: Collection<PersonId>) = rows.filter { it.personId in people }
}
