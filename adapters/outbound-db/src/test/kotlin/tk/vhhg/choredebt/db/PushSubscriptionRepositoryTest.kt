package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.PushSubscription
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.PushSubscriptionRepository
import tk.vhhg.choredebt.testsupport.PostgresDataJpaTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Import(PushSubscriptionRepositoryImpl::class, PersonRepositoryImpl::class)
@Suppress("SpringJavaInjectionPointsAutowiringInspection")
class PushSubscriptionRepositoryTest(
    @Autowired val subscriptionRepo: PushSubscriptionRepository,
    @Autowired val personRepo: PersonRepository,
) : PostgresDataJpaTest() {

    @Test
    fun personHasSeveralDevices() {
        val ann = person("ann")
        val bob = person("bob")
        val phone = device(ann, "phone")
        val laptop = device(ann, "laptop")
        val other = device(bob, "other")
        listOf(phone, laptop, other).forEach(subscriptionRepo::save)

        assertEquals(setOf(phone, laptop), subscriptionRepo.list(listOf(ann)).toSet())
        assertEquals(setOf(phone, laptop, other), subscriptionRepo.list(listOf(ann, bob)).toSet())
        subscriptionRepo.remove(phone.endpoint)
        subscriptionRepo.remove(phone.endpoint)
        assertEquals(listOf(laptop), subscriptionRepo.list(listOf(ann)))
        assertTrue(subscriptionRepo.list(emptyList()).isEmpty())
    }

    @Test
    fun deviceBelongsToWhoeverSubscribedLast() {
        val ann = person("ann")
        val bob = person("bob")
        subscriptionRepo.save(device(ann, "shared"))
        val renewed = device(bob, "shared").copy(publicKey = "new-key", secret = "new-secret")

        subscriptionRepo.save(renewed)

        assertTrue(subscriptionRepo.list(listOf(ann)).isEmpty())
        assertEquals(listOf(renewed), subscriptionRepo.list(listOf(bob)))
    }

    private fun device(personId: PersonId, name: String) =
        PushSubscription(personId, "https://push.example.com/$name", "key", "secret")

    private fun person(name: String): PersonId = personRepo.add(
        Person(PersonId(0), name, GroupId(1), dative = name, username = name),
    )
}
