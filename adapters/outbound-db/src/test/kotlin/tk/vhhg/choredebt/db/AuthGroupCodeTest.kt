package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.annotation.Import
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.test.context.TestPropertySource
import tk.vhhg.choredebt.db.entity.PersonEntity
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.port.GroupPasswordRepository
import tk.vhhg.choredebt.service.RotateGroupCodeService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@DataJpaTest
@EntityScan
@EnableJpaRepositories
@EnableConfigurationProperties(AuthProperties::class)
@TestPropertySource(
    properties = [
        "spring.flyway.enabled=false",
        "auth.issuer=test-issuer",
        "auth.jwt-secret=01234567890123456789012345678901",
        "auth.access-token-expiration=3600",
        "auth.refresh-token-expiration=86400",
    ]
)
@Import(
    AuthRepositoryImpl::class,
    GroupPasswordRepositoryImpl::class,
    PersonRepositoryImpl::class,
    RotateGroupCodeService::class,
)
class AuthGroupCodeTest(
    @Autowired val authRepository: AuthRepository,
    @Autowired val groupPasswordRepository: GroupPasswordRepository,
    @Autowired val personJpaRepository: PersonJpaRepository,
    @Autowired val refreshTokenJpaRepository: RefreshTokenJpaRepository,
    @Autowired val groupPasswordJpaRepository: GroupPasswordJpaRepository,
) {

    private val bcrypt: Argon2PasswordEncoder get() = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()

    @Test
    fun joinWithValidCodeAddsPersonAndRotatesCode() {
        seedPerson("host", groupId = 1)
        groupPasswordRepository.insert(GroupId(1), "JOIN1")

        val result = authRepository.register("newbie", "secret", "JOIN1")

        assertTrue(result is AuthResult.Success)
        assertEquals(1, personJpaRepository.findByUsername("newbie")?.groupId)
        assertNull(groupPasswordRepository.findByPassword("JOIN1"))
        assertNotEquals("JOIN1", groupPasswordRepository.findByGroupId(GroupId(1)))
    }

    @Test
    fun spentCodeCannotBeReused() {
        seedPerson("host", groupId = 1)
        groupPasswordRepository.insert(GroupId(1), "SPENT")
        authRepository.register("first", "secret", "SPENT")

        val second = authRepository.register("second", "secret", "SPENT")

        assertEquals(AuthResult.GroupCodeIncorrect, second)
    }

    @Test
    fun usernameTakenDoesNotBurnGroupCode() {
        seedPerson("taken", groupId = 1)
        groupPasswordRepository.insert(GroupId(1), "KEEP1")

        val result = authRepository.register("taken", "secret", "KEEP1")

        assertEquals(AuthResult.UsernameTaken, result)
        assertEquals("KEEP1", groupPasswordRepository.findByGroupId(GroupId(1)))
    }

    @Test
    fun invalidUsernameDoesNotBurnGroupCode() {
        seedPerson("host", groupId = 1)
        groupPasswordRepository.insert(GroupId(1), "KEEP2")

        val result = authRepository.register("-bad", "secret", "KEEP2")

        assertEquals(AuthResult.InvalidUsername, result)
        assertEquals("KEEP2", groupPasswordRepository.findByGroupId(GroupId(1)))
        assertNull(personJpaRepository.findByUsername("-bad"))
    }

    @Test
    fun restoreWithUserFromWrongGroupDoesNotRotateCode() {
        seedPerson("alice", groupId = 1)
        seedPerson("bob", groupId = 2)
        groupPasswordRepository.insert(GroupId(1), "GRP01")

        val result = authRepository.restorePassword("bob", "new-pass", "GRP01")

        assertEquals(AuthResult.GroupCodeIncorrect, result)
        assertEquals("GRP01", groupPasswordRepository.findByGroupId(GroupId(1)))
    }

    private fun seedPerson(
        username: String,
        groupId: Int,
        password: String = "seed-pass",
    ): PersonEntity = personJpaRepository.save(
        PersonEntity(
            name = username,
            dative = username,
            username = username,
            passwordHash = bcrypt.encode(password)!!,
            groupId = groupId,
        )
    )
}
