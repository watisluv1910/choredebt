package tk.vhhg.choredebt.push

import com.interaso.webpush.VapidKeys
import com.interaso.webpush.WebPush
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Component
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.forLog
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushMessage
import tk.vhhg.choredebt.model.PushSubscription
import tk.vhhg.choredebt.port.PushDeliveryPort
import tk.vhhg.choredebt.port.PushSubscriptionRepository
import tk.vhhg.choredebt.service.AppProperties
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Web Push implementation of [PushDeliveryPort].
 *
 * A message is encrypted for every device and handed to the push service of the
 * browser vendor, which wakes the device even when the app is closed. Sending
 * runs on a few background threads, so a slow service never delays the request
 * that caused the message. Messages with one topic replace each other on the
 * device, so they always use the same thread and arrive in order. A message that
 * cannot be sent is logged and dropped; a device its push service no longer
 * knows is forgotten.
 *
 * Without keys in [PushProperties] notifications are off.
 *
 */
@Component
class WebPushDelivery(
    private val subscriptionRepository: PushSubscriptionRepository,
    private val properties: PushProperties,
    appProperties: AppProperties,
) : PushDeliveryPort, AutoCloseable {

    private val log = KotlinLogging.logger {}
    private val json = JsonMapper.builder().build()
    private val http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build()
    private val senders = Thread.ofPlatform().name("push-", 1).factory().let { threads ->
        List(SENDERS) { Executors.newSingleThreadExecutor(threads) }
    }

    private val webPush: WebPush? = if (properties.publicKey.isBlank()) null else WebPush(
        // Push services want an https address to contact the sender.
        subject = "https://" + appProperties.publicUrl.substringAfter("://"),
        vapidKeys = VapidKeys.fromUncompressedBytes(properties.publicKey, properties.privateKey),
    )

    override val publicKey: String? = properties.publicKey.ifBlank { null }

    /**
     * Check the push service against [PushProperties.allowedHosts] and try the keys.
     *
     * @param subscription device that asks for messages.
     *
     * @return `false` for an unknown address or unusable keys, and always when notifications are off.
     */
    override fun accepts(subscription: PushSubscription): Boolean {
        val sender = webPush ?: return false
        val address = runCatching { URI(subscription.endpoint) }.getOrNull() ?: return false
        val known = address.scheme == "https" && address.port == -1 && properties.allows(address.host.orEmpty())
        if (!known) {
            log.warn(AppMarkers.PUSH) { "unknown push service host=${address.host?.forLog()}" }
            return false
        }
        return subscription.endpoint.length <= MAX_ENDPOINT_LENGTH &&
            subscription.publicKey.length <= MAX_KEY_LENGTH &&
            subscription.secret.length <= MAX_KEY_LENGTH &&
            runCatching { sender.encrypt(subscription, ByteArray(0)) }.isSuccess
    }

    /**
     * Queue a message for every device of the recipients.
     *
     * @param recipients people to notify.
     * @param message    text and target page; a very long text is cut to fit the size limit of push services.
     */
    override fun deliver(recipients: Collection<PersonId>, message: PushMessage) {
        val sender = webPush ?: return
        val payload = json.writeValueAsBytes(message.copy(body = message.body.take(MAX_BODY_LENGTH)))
        senders[Math.floorMod(message.topic.hashCode(), SENDERS)].execute {
            runCatching { subscriptionRepository.list(recipients) }
                .onFailure { error -> log.warn(AppMarkers.PUSH, error) { "devices unavailable" } }
                .getOrDefault(emptyList())
                .forEach { device ->
                    runCatching { send(sender, device, payload, message.topic) }.onFailure { error ->
                        log.warn(AppMarkers.PUSH, error) { "push failed person=${device.personId.value}" }
                    }
                }
        }
    }

    /**
     * Send what is already queued, then stop the background threads.
     */
    override fun close() {
        senders.forEach { it.shutdown() }
        val deadline = System.nanoTime() + SHUTDOWN_TIMEOUT.toNanos()
        senders.filterNot { it.awaitTermination(deadline - System.nanoTime(), TimeUnit.NANOSECONDS) }
            .forEach { it.shutdownNow() }
    }

    private fun send(sender: WebPush, device: PushSubscription, payload: ByteArray, topic: String) {
        val request = HttpRequest.newBuilder(URI(device.endpoint))
            .timeout(REQUEST_TIMEOUT)
            .POST(HttpRequest.BodyPublishers.ofByteArray(sender.encrypt(device, payload)))
        sender.getHeaders(device.endpoint, TTL_SECONDS, topic, WebPush.Urgency.Normal)
            .forEach { (name, value) -> request.setHeader(name, value) }
        val response = http.send(request.build(), HttpResponse.BodyHandlers.ofString())
        when (response.statusCode()) {
            in 200..299 -> log.debug(AppMarkers.PUSH) { "push sent person=${device.personId.value} topic=$topic" }
            404, 410 -> {
                subscriptionRepository.remove(device.endpoint)
                log.info(AppMarkers.PUSH) { "device is gone person=${device.personId.value}" }
            }
            else -> log.warn(AppMarkers.PUSH) {
                "push refused person=${device.personId.value} status=${response.statusCode()} " +
                    "answer=${response.body().forLog()}"
            }
        }
    }

    private fun WebPush.encrypt(device: PushSubscription, payload: ByteArray): ByteArray =
        getBody(payload, decode(device.publicKey), decode(device.secret))

    private fun decode(key: String): ByteArray = Base64.getUrlDecoder().decode(key)

    private companion object {
        const val SENDERS = 4
        /** A device that was offline longer does not get the message. */
        const val TTL_SECONDS = 7 * 24 * 3600
        const val MAX_ENDPOINT_LENGTH = 2048
        const val MAX_KEY_LENGTH = 255
        /** Push services accept 4 KB; one character may take several bytes. */
        const val MAX_BODY_LENGTH = 1000
        val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(3)
        val REQUEST_TIMEOUT: Duration = Duration.ofSeconds(10)
        val SHUTDOWN_TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}
