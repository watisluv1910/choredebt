package tk.vhhg.choredebt.service

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushSubscription
import tk.vhhg.choredebt.port.PushDeliveryPort
import tk.vhhg.choredebt.port.PushSubscriptionRepository

/**
 * Application service that turns notifications on for one device.
 */
@Service
class SubscribePushService(
    private val subscriptionRepository: PushSubscriptionRepository,
    private val push: PushDeliveryPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Remember a device and show a test notification on the person's devices.
     *
     * @param subscription device and its owner.
     * @param confirm      `false` when the browser merely repeats a known subscription.
     *
     * @return `false` when [PushDeliveryPort.accepts] refuses the device.
     */
    @Transactional
    operator fun invoke(subscription: PushSubscription, confirm: Boolean): Boolean {
        if (!push.accepts(subscription)) {
            log.warn(AppMarkers.PUSH) { "subscription rejected person=${subscription.personId.value}" }
            return false
        }
        subscriptionRepository.save(subscription)
        if (confirm) {
            pushAfterCommit(push, listOf(subscription.personId), PushFormatter.test())
            log.info(AppMarkers.PUSH) { "subscribed person=${subscription.personId.value}" }
        }
        return true
    }
}

/**
 * Application service that turns notifications off for one device.
 */
@Service
class UnsubscribePushService(
    private val subscriptionRepository: PushSubscriptionRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Forget a device of the person.
     *
     * @param personId owner of the device.
     * @param endpoint address of the device; somebody else's one is ignored.
     */
    @Transactional
    operator fun invoke(personId: PersonId, endpoint: String) {
        val own = subscriptionRepository.list(listOf(personId)).any { it.endpoint == endpoint }
        if (own) subscriptionRepository.remove(endpoint)
        log.info(AppMarkers.PUSH) { "unsubscribed person=${personId.value} found=$own" }
    }
}
