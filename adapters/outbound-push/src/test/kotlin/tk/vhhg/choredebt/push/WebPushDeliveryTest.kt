package tk.vhhg.choredebt.push

import com.interaso.webpush.VapidKeys
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushMessage
import tk.vhhg.choredebt.model.PushSubscription
import tk.vhhg.choredebt.port.PushSubscriptionRepository
import tk.vhhg.choredebt.service.AppProperties
import tools.jackson.databind.json.JsonMapper
import java.security.Signature
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebPushDeliveryTest {

    private val keys = VapidKeys.generate()
    private val properties = PushProperties(
        publicKey = FakeDevice.encode(keys.applicationServerKey),
        privateKey = FakeDevice.encode(FakeDevice.coordinate(keys.privateKey.s)),
    )
    private val devices = InMemorySubscriptions()
    private val delivery = WebPushDelivery(devices, properties, AppProperties("https://home.example.com"))
    private val message = PushMessage("Продукты", "Боб должен Алисе 10,00", "/app/debts", "debt-7")
    private val phone = FakeDevice(1)

    @AfterTest
    fun tearDown() = phone.close()

    @Test
    fun deviceReadsMessage() {
        devices.save(phone.subscription)

        delivery.deliver(listOf(PersonId(1), PersonId(2)), message)
        delivery.close()

        val request = phone.requests.single()
        assertEquals("aes128gcm", request.headers["Content-encoding"])
        assertEquals("debt-7", request.headers["Topic"])
        assertTrue(request.headers.getValue("Ttl").toInt() > 0)
        val text = JsonMapper.builder().build().readTree(phone.decrypt(request.body))
        assertEquals("Продукты", text["title"].asString())
        assertEquals("Боб должен Алисе 10,00", text["body"].asString())
        assertEquals("/app/debts", text["page"].asString())
        assertEquals("debt-7", text["topic"].asString())
    }

    @Test
    fun pushServiceCanVerifySender() {
        devices.save(phone.subscription)

        delivery.deliver(listOf(PersonId(1)), message)
        delivery.close()

        val authorization = phone.requests.single().headers.getValue("Authorization")
        val (token, key) = Regex("vapid t=(.+), k=(.+)").matchEntire(authorization)!!.destructured
        assertEquals(properties.publicKey, key)
        val (header, claims, signature) = token.split(".")
        val decoder = Base64.getUrlDecoder()
        assertTrue(
            Signature.getInstance("SHA256withECDSAinP1363Format").run {
                initVerify(FakeDevice.publicKey(decoder.decode(key)))
                update("$header.$claims".toByteArray())
                verify(decoder.decode(signature))
            }
        )
        val payload = JsonMapper.builder().build().readTree(decoder.decode(claims))
        assertEquals(phone.origin, payload["aud"].asString())
        assertEquals("https://home.example.com", payload["sub"].asString())
        assertTrue(payload["exp"].asLong() > Instant.now().epochSecond)
    }

    @Test
    fun messagesOfOneTopicArriveInOrder() {
        val slowAtFirst = FakeDevice(1) { number -> if (number == 1) Thread.sleep(300) }
        devices.save(slowAtFirst.subscription)

        delivery.deliver(listOf(PersonId(1)), message)
        delivery.deliver(listOf(PersonId(1)), message.copy(title = "Операция отменена"))
        delivery.close()
        slowAtFirst.close()

        val titles = slowAtFirst.requests.map {
            JsonMapper.builder().build().readTree(slowAtFirst.decrypt(it.body))["title"].asString()
        }
        assertEquals(listOf("Продукты", "Операция отменена"), titles)
    }

    @Test
    fun deviceUnknownToPushServiceIsForgotten() {
        val gone = FakeDevice(1, status = 410)
        val busy = FakeDevice(1, status = 503)
        listOf(gone, busy, phone).forEach { devices.save(it.subscription) }

        delivery.deliver(listOf(PersonId(1)), message)
        delivery.close()
        listOf(gone, busy).forEach { it.close() }

        assertEquals(setOf(busy.subscription, phone.subscription), devices.list(listOf(PersonId(1))).toSet())
        assertEquals(1, phone.requests.size)
    }

    @Test
    fun unreachablePushServiceDoesNotStopOthers() {
        val closed = FakeDevice(1).also { it.close() }
        listOf(closed, phone).forEach { devices.save(it.subscription) }

        delivery.deliver(listOf(PersonId(1)), message.copy(body = "я".repeat(5_000)))
        delivery.close()

        assertEquals(2, devices.list(listOf(PersonId(1))).size)
        assertTrue(phone.requests.single().body.size <= 4096)
    }

    @Test
    fun onlyKnownPushServicesAreAccepted() {
        listOf(
            "https://fcm.googleapis.com/fcm/send/id",
            "https://updates.push.services.mozilla.com/wpush/v2/id",
            "https://web.push.apple.com/id",
            "https://wns2-par02p.notify.windows.com/w/?token=id",
        ).forEach { assertTrue(delivery.accepts(phone.subscription.copy(endpoint = it)), it) }
        listOf(
            phone.subscription.endpoint,
            "http://fcm.googleapis.com/fcm/send/id",
            "https://fcm.googleapis.com:8443/fcm/send/id",
            "https://fcm.googleapis.com@127.0.0.1/id",
            "https://fcm.googleapis.com.example.com/id",
            "https://push.apple.com.example.com/id",
            "https://notpush.apple.com/id",
            "https://169.254.169.254/latest/meta-data",
            "https://fcm.googleapis.com/" + "x".repeat(2048),
            "not an address",
            "",
        ).forEach { assertFalse(delivery.accepts(phone.subscription.copy(endpoint = it)), it) }
    }

    @Test
    fun unusableKeysAreRefused() {
        val known = phone.subscription.copy(endpoint = "https://fcm.googleapis.com/fcm/send/id")
        assertTrue(delivery.accepts(known))
        assertFalse(delivery.accepts(known.copy(publicKey = "")))
        assertFalse(delivery.accepts(known.copy(publicKey = "key with spaces")))
        assertFalse(delivery.accepts(known.copy(publicKey = FakeDevice.encode(ByteArray(65) { 4 }))))
        assertFalse(delivery.accepts(known.copy(secret = "")))
        assertFalse(delivery.accepts(known.copy(secret = "A".repeat(300))))
    }

    @Test
    fun notificationsAreOffWithoutKeys() {
        val off = WebPushDelivery(devices, PushProperties(), AppProperties())
        devices.save(phone.subscription)

        off.deliver(listOf(PersonId(1)), message)
        off.close()

        assertNull(off.publicKey)
        assertFalse(off.accepts(phone.subscription.copy(endpoint = "https://fcm.googleapis.com/fcm/send/id")))
        assertTrue(phone.requests.isEmpty())
        assertFailsWith<IllegalArgumentException> { PushProperties(publicKey = properties.publicKey) }
    }
}

private class InMemorySubscriptions : PushSubscriptionRepository {
    private val rows = ConcurrentHashMap<String, PushSubscription>()

    override fun save(subscription: PushSubscription) {
        rows[subscription.endpoint] = subscription
    }

    override fun remove(endpoint: String) {
        rows.remove(endpoint)
    }

    override fun list(people: Collection<PersonId>) = rows.values.filter { it.personId in people }
}
