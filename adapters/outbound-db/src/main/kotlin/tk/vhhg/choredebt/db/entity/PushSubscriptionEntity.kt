package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushSubscription

/**
 * JPA mapping of [PushSubscription] onto `push_subscriptions`.
 *
 * `endpoint` is the primary key, so a browser belongs to one person at a time.
 *
 */
@Entity
@Table(name = "push_subscriptions")
class PushSubscriptionEntity(
    @Id
    @Column(name = "endpoint")
    val endpoint: String,

    @Column(name = "person_id", nullable = false)
    val personId: Int,

    @Column(name = "public_key", nullable = false)
    val publicKey: String,

    @Column(name = "secret", nullable = false)
    val secret: String,
)

/**
 * Maps this row to [PushSubscription].
 *
 * @return domain subscription.
 */
fun PushSubscriptionEntity.toDomain() = PushSubscription(
    personId = PersonId(personId),
    endpoint = endpoint,
    publicKey = publicKey,
    secret = secret,
)
