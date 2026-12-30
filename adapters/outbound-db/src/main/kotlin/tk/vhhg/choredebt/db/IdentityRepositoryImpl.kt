package tk.vhhg.choredebt.db

import jakarta.persistence.EntityManager
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.PersonEntity
import tk.vhhg.choredebt.db.entity.toPerson
import tk.vhhg.choredebt.model.Identity
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.IdentityRepository
import kotlin.jvm.optionals.getOrNull

/**
 * JPA implementation of [IdentityRepository].
 *
 * The account id of the identity provider is stored on
 * `persons.identity_subject`, which is unique.
 *
 */
@Repository
class IdentityRepositoryImpl(
    private val personJpaRepository: PersonJpaRepository,
    private val entityManager: EntityManager,
) : IdentityRepository {

    /**
     * Load a person by provider account.
     *
     * @param subject `persons.identity_subject`.
     *
     * @return mapped person, or `null`.
     */
    override fun findPerson(subject: String): Person? =
        personJpaRepository.findByIdentitySubject(subject)?.toPerson()

    /**
     * Look the username up in `persons` ignoring case.
     *
     * @param username login name.
     *
     * @return `true` when a row has it.
     */
    override fun existsByUsername(username: String): Boolean =
        personJpaRepository.existsByUsernameIgnoreCase(username)

    /**
     * Insert a person in a fresh group id from [PersonJpaRepository.findNextGroupId].
     *
     * @param identity verified account.
     *
     * @return the linked person, or `null` when the username is taken by a
     * person without an account.
     */
    @Transactional
    override fun createPerson(identity: Identity): Person? {
        lockSubject(identity.subject)
        findPerson(identity.subject)?.let { return it }
        if (personJpaRepository.existsByUsernameIgnoreCase(identity.username)) return null

        return personJpaRepository.save(
            PersonEntity(
                name = identity.name,
                dative = identity.name,
                username = identity.username,
                groupId = personJpaRepository.findNextGroupId().toInt(),
                identitySubject = identity.subject,
            )
        ).toPerson()
    }

    /**
     * Serialize first sign-ins of one account until the current transaction commits.
     *
     * A browser may open several pages at once right after login. The unique
     * index remains the source of truth; this transaction-scoped advisory lock
     * lets the second request see the committed person instead of a constraint
     * exception.
     */
    private fun lockSubject(subject: String) {
        entityManager.createNativeQuery("SELECT 1 FROM pg_advisory_xact_lock(:namespace, :subjectHash)")
            .setParameter("namespace", SIGN_IN_LOCK_NAMESPACE)
            .setParameter("subjectHash", subject.hashCode())
            .resultList
    }

    /**
     * Store a changed username unless another person has it.
     *
     * @param personId primary key.
     * @param username new `persons.username`.
     */
    @Transactional
    override fun updateUsername(personId: PersonId, username: String) {
        val holder = personJpaRepository.findFirstByUsernameIgnoreCaseOrderByIdAsc(username)
        if (holder != null && holder.id != personId.value) return
        val person = personJpaRepository.findById(personId.value).getOrNull() ?: return
        person.username = username
        personJpaRepository.save(person)
    }

    private companion object {
        const val SIGN_IN_LOCK_NAMESPACE = 1_128_813_127
    }
}
