package tk.vhhg.choredebt.db

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.PersonEntity
import tk.vhhg.choredebt.db.entity.RefreshTokenEntity
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.UsernameRules
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.port.GroupPasswordRepository
import tk.vhhg.choredebt.service.RotateGroupCodeService
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64

@Repository
class AuthRepositoryImpl(
    private val personJpaRepository: PersonJpaRepository,
    private val refreshTokenJpaRepository: RefreshTokenJpaRepository,
    private val groupPasswordRepository: GroupPasswordRepository,
    private val groupPasswordJpaRepository: GroupPasswordJpaRepository,
    private val rotateGroupCodeService: RotateGroupCodeService,
    private val authProperties: AuthProperties,
) : AuthRepository {

    private val bcrypt: Argon2PasswordEncoder get() = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()

    private val msgDigest = MessageDigest.getInstance("SHA-256")

    override fun login(
        username: String,
        password: String
    ): AuthResult {
        val person: PersonEntity = personJpaRepository.findByUsername(username)
            ?: return AuthResult.UsernameDoesNotExist
        if (!bcrypt.matches(password, person.passwordHash)) {
            return AuthResult.PasswordIncorrect
        }
        val pair = issueTokenPair(person)
        persistRefreshToken(person, pair.second)
        return AuthResult.Success(pair)
    }

    @Transactional
    override fun register(
        username: String,
        password: String,
        groupPassword: String?
    ): AuthResult {
        if (!UsernameRules.isValid(username)) return AuthResult.InvalidUsername

        val person: PersonEntity? = personJpaRepository.findByUsername(username)
        if (person != null) return AuthResult.UsernameTaken

        val joiningExistingGroup = groupPassword != null
        val groupId = if (groupPassword == null) {
            groupPasswordJpaRepository.findNextId()
        } else {
            groupPasswordRepository.findByPassword(groupPassword)?.value
        } ?: return AuthResult.GroupCodeIncorrect

        val entity = PersonEntity(
            name = username,
            dative = username,
            username = username,
            passwordHash = bcrypt.encode(password)!!,
            groupId = groupId,
        )
        val newPerson = personJpaRepository.save(entity)
        if (joiningExistingGroup) {
            rotateGroupCodeService(GroupId(groupId), refreshSplitter = true)
        }
        val pair = issueTokenPair(newPerson)
        persistRefreshToken(newPerson, pair.second)
        return AuthResult.Success(pair)
    }

    @Transactional
    override fun restorePassword(
        username: String,
        newPassword: String,
        groupPassword: String,
    ): AuthResult {
        val groupId = groupPasswordRepository.findByPassword(groupPassword)
            ?: return AuthResult.GroupCodeIncorrect
        val person = personJpaRepository.findByUsername(username)
            ?: return AuthResult.UsernameDoesNotExist
        if (person.groupId != groupId.value) {
            return AuthResult.GroupCodeIncorrect
        }
        val updated = personJpaRepository.save(
            PersonEntity(
                id = person.id,
                name = person.name,
                dative = person.dative,
                username = person.username,
                passwordHash = bcrypt.encode(newPassword)!!,
                groupId = person.groupId,
                gender = person.gender,
            )
        )
        rotateGroupCodeService(groupId, refreshSplitter = false)
        val pair = issueTokenPair(updated)
        persistRefreshToken(updated, pair.second)
        return AuthResult.Success(pair)
    }

    override fun refresh(refreshToken: String): Pair<String, String>? {
        // TODO: add refresh token expiration
        val tokenHash = msgDigest.digest(refreshToken.toByteArray()).let {
            Base64.getEncoder().encodeToString(it)
        }
        val person =
            refreshTokenJpaRepository.findByTokenHash(tokenHash)?.person
        if (person == null) {
            println("NULL")
            return null
        }
        refreshTokenJpaRepository.deleteByTokenHash(tokenHash)
        val pair = issueTokenPair(person)
        persistRefreshToken(person, pair.second)
        return pair
    }

    private fun persistRefreshToken(person: PersonEntity, refreshToken: String) {
        val hash = msgDigest.digest(refreshToken.toByteArray()).let {
            Base64.getEncoder().encodeToString(it)
        }
        refreshTokenJpaRepository.save(
            RefreshTokenEntity(
                tokenHash = hash,
                person = person,
            )
        )
    }

    private fun issueTokenPair(person: PersonEntity): Pair<String, String> {
        val secret = authProperties.jwtSecret
        val issuer = authProperties.issuer

        val accessTokenExpiryMs = authProperties.accessTokenExpiration
        val refreshTokenExpiryMs = authProperties.refreshTokenExpiration

        val now = Instant.now()

        val algorithm = Algorithm.HMAC256(secret)

        val accessToken = JWT.create()
            .withIssuer(issuer)
            .withIssuedAt(now)
            .withExpiresAt(now.plusSeconds(accessTokenExpiryMs))
            .withClaim("username", person.name)
            .withClaim("personId", person.id)
            .sign(algorithm)

        val refreshToken = JWT.create()
            .withIssuer(issuer)
            .withIssuedAt(now)
            .withExpiresAt(now.plusSeconds(refreshTokenExpiryMs))
            .withClaim("username", person.name)
            .withClaim("personId", person.id)
            .sign(algorithm)

        return Pair(accessToken, refreshToken)
    }

    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? {
        return try {
            val secret = authProperties.jwtSecret
            val issuer = authProperties.issuer

            println(token)
            println("$secret, $issuer")

            val algorithm = Algorithm.HMAC256(secret)
            val verifier = JWT.require(algorithm)
                .withIssuer(issuer)
                .build()

            val decodedJWT = verifier.verify(token)
            println(decodedJWT)

            val username = decodedJWT.getClaim("username").asString()
            val personId = decodedJWT.getClaim("personId").asInt()

            if (username == null || personId == null) {
                return null
            }

            Pair(username, PersonId(personId))
        } catch (e: Exception) {
            println(e.message)
            null
        }
    }

}
