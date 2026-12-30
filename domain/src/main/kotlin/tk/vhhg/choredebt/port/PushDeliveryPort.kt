package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushMessage
import tk.vhhg.choredebt.model.PushSubscription

/**
 * Outbound port for notifications on people's devices.
 *
 * Application services call [deliver] after a successful commit; adapters look
 * up the devices and send the message in the background.
 *
 */
interface PushDeliveryPort {
    /**
     * Key browsers need to subscribe, or `null` when notifications are not configured.
     */
    val publicKey: String?

    /**
     * Tell whether a device described by a browser can receive messages.
     *
     * The server will send requests to the address it is given, so only push
     * services known to the adapter are accepted.
     *
     * @param subscription device that asks for messages.
     *
     * @return `false` for an unknown address or unusable keys.
     */
    fun accepts(subscription: PushSubscription): Boolean

    /**
     * Send a message to every device of the recipients without waiting for the result.
     *
     * @param recipients people to notify.
     * @param message    text and target page.
     */
    fun deliver(recipients: Collection<PersonId>, message: PushMessage)
}

/**
 * No-op [PushDeliveryPort] that discards messages.
 *
 * Used as the constructor default on application services so callers without a
 * push adapter (for example unit tests) do not send anything.
 *
 */
object NoOpPushDeliveryPort : PushDeliveryPort {
    override val publicKey: String? = null
    override fun accepts(subscription: PushSubscription): Boolean = false
    override fun deliver(recipients: Collection<PersonId>, message: PushMessage) = Unit
}
