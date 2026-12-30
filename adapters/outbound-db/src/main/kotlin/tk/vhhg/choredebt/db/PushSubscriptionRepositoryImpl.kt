package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.toDomain
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushSubscription
import tk.vhhg.choredebt.port.PushSubscriptionRepository

/**
 * JPA implementation of [PushSubscriptionRepository].
 *
 * Stores one row per browser on `push_subscriptions`.
 *
 */
@Repository
class PushSubscriptionRepositoryImpl(
    private val subscriptionJpaRepository: PushSubscriptionJpaRepository,
) : PushSubscriptionRepository {

    /**
     * Write the device over the row with the same endpoint.
     *
     * @param subscription domain subscription to persist.
     */
    @Transactional
    override fun save(subscription: PushSubscription) {
        subscriptionJpaRepository.replace(
            subscription.endpoint,
            subscription.personId.value,
            subscription.publicKey,
            subscription.secret,
        )
    }

    /**
     * Delete the device, if it is stored.
     *
     * @param endpoint primary key.
     */
    @Transactional
    override fun remove(endpoint: String) {
        subscriptionJpaRepository.removeByEndpoint(endpoint)
    }

    /**
     * Load the devices of several people.
     *
     * @param people owners.
     *
     * @return mapped subscriptions.
     */
    override fun list(people: Collection<PersonId>): List<PushSubscription> =
        subscriptionJpaRepository.findByPersonIdIn(people.map { it.value }).map { it.toDomain() }
}
