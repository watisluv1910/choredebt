package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushSubscription

/**
 * Persistence port for devices that receive notifications.
 *
 * Application services store and remove [PushSubscription]s; the push adapter
 * reads them. Implementations keep one row per
 * [endpoint][PushSubscription.endpoint].
 *
 */
interface PushSubscriptionRepository {
    /**
     * Store a subscription, replacing the one with the same endpoint.
     *
     * A browser shared by two people belongs to whoever subscribed last.
     *
     * @param subscription device to remember.
     */
    fun save(subscription: PushSubscription)

    /**
     * Forget a device.
     *
     * @param endpoint address of the device.
     */
    fun remove(endpoint: String)

    /**
     * List devices of several people.
     *
     * @param people owners of the devices.
     *
     * @return subscriptions in no particular order.
     */
    fun list(people: Collection<PersonId>): List<PushSubscription>
}
