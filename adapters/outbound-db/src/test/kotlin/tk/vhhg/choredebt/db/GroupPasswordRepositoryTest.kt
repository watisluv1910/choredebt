package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.annotation.Import
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.PersonEntity
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.GroupPasswordRepository
import tk.vhhg.choredebt.port.PersonRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@DataJpaTest
@EntityScan
@EnableJpaRepositories
@TestPropertySource(properties = ["spring.flyway.enabled=false"])
@Import(GroupPasswordRepositoryImpl::class, PersonRepositoryImpl::class)
class GroupPasswordRepositoryTest(
    @Autowired val groupPasswordRepo: GroupPasswordRepository,
    @Autowired val personRepo: PersonRepository,
    @Autowired val personJpaRepository: PersonJpaRepository,
) {

    @Test
    fun lazyCreateUsesNewAlphabet() {
        val person = personJpaRepository.save(
            PersonEntity(
                name = "Alice",
                groupId = 1,
                gender = null,
                dative = "Alice",
                passwordHash = "hash",
                username = "alice",
            )
        )

        val code = personRepo.getGroupPassword(PersonId(person.id))

        assertNotNull(code)
        assertEquals(5, code.length)
        assertFalse('I' in code, "code contains I: $code")
        assertFalse('O' in code, "code contains O: $code")
    }

    @Test
    fun findByPasswordRoundTrip() {
        groupPasswordRepo.insert(GroupId(1), "ABCDE")

        assertEquals(GroupId(1), groupPasswordRepo.findByPassword("ABCDE"))
    }

    @Test
    fun updatePasswordInvalidatesOld() {
        groupPasswordRepo.insert(GroupId(1), "OLDCD")

        groupPasswordRepo.updatePassword(GroupId(1), "NEWCD")

        assertNull(groupPasswordRepo.findByPassword("OLDCD"))
        assertEquals("NEWCD", groupPasswordRepo.findByGroupId(GroupId(1)))
    }

    @Test
    @Transactional
    fun findByGroupIdForUpdateReturnsCurrent() {
        groupPasswordRepo.insert(GroupId(1), "ABCDE")

        assertEquals("ABCDE", groupPasswordRepo.findByGroupIdForUpdate(GroupId(1)))
    }
}
