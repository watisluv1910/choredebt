package tk.vhhg.choredebt.db

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import jakarta.persistence.EntityManager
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
import io.github.oshai.kotlinlogging.KotlinLogging
import tk.vhhg.choredebt.log.AppMarkers

/**
 * JPA implementation of [AuthRepository].
 *
 * Passwords are hashed with Argon2. Access and refresh JWTs are HMAC-256 signed
 * using [AuthProperties]. Only a SHA-256/Base64 digest of the refresh token
 * is stored on [RefreshTokenEntity].
 *
 */
@Repository
class AuthRepositoryImpl(
    private val personJpaRepository: PersonJpaRepository,
    private val refreshTokenJpaRepository: RefreshTokenJpaRepository,
    private val groupPasswordRepository: GroupPasswordRepository,
    private val groupPasswordJpaRepository: GroupPasswordJpaRepository,
    private val rotateGroupCodeService: RotateGroupCodeService,
    private val authProperties: AuthProperties,
    private val entityManager: EntityManager,
) : AuthRepository {

    private val log = KotlinLogging.logger {}

    private val bcrypt: Argon2PasswordEncoder get() = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()

    private val msgDigest = MessageDigest.getInstance("SHA-256")

    /**
     * Authenticate an existing user and issue a new token pair.
     *
     * @param username login name looked up on [PersonEntity].
     * @param password plaintext password checked against the stored Argon2 hash.
     *
     * @return [AuthResult.Success] with `(access, refresh)`,
     * [AuthResult.UsernameDoesNotExist], or [AuthResult.PasswordIncorrect].
     */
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

    /**
     * Create a person, optionally joining an existing group, and issue tokens.
     *
     * When `groupPassword` is `null`, the new person is placed in a
     * fresh group id from [GroupPasswordJpaRepository.findNextId].
     * When it is present, the person joins that group and
     * [RotateGroupCodeService] runs with `refreshSplitter = true`.
     *
     * @param username      new login; must match [UsernameRules].
     * @param password      plaintext password to Argon2-hash.
     * @param groupPassword existing group join code, or `null` to start a new group.
     *
     * @return [AuthResult.Success] or a validation failure
     * ([AuthResult.InvalidUsername], [AuthResult.UsernameTaken],
     * [AuthResult.GroupCodeIncorrect]).
     */
    @Transactional
    override fun register(
        username: String,
        password: String,
        groupPassword: String?
    ): AuthResult {
        if (!UsernameRules.isValid(username)) return AuthResult.InvalidUsername

        lockRegistrationUsername(username)
        val person: PersonEntity? = personJpaRepository.findByUsername(username)
        if (person != null) return AuthResult.UsernameTaken

        val joiningExistingGroup = groupPassword != null
        val groupId = if (groupPassword == null) {
            groupPasswordJpaRepository.findNextId().toInt()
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

    /**
     * Serialize registrations for the same username until the current
     * transaction commits.
     *
     * The database unique index remains the source of truth. This
     * transaction-scoped advisory lock lets a concurrent request observe the
     * committed account and return [AuthResult.UsernameTaken] instead of
     * surfacing a constraint exception.
     */
    private fun lockRegistrationUsername(username: String) {
        entityManager.createNativeQuery(
            """
            SELECT 1
            FROM pg_advisory_xact_lock(:namespace, :usernameHash)
            """.trimIndent()
        )
            .setParameter("namespace", REGISTRATION_USERNAME_LOCK_NAMESPACE)
            .setParameter("usernameHash", username.hashCode())
            .resultList
    }

    /**
     * Replace a password after proving membership with the current group join code.
     *
     * On success the group code is rotated with `refreshSplitter = false`
     * and a new token pair is issued.
     *
     * @param username      account to update.
     * @param newPassword   plaintext replacement password.
     * @param groupPassword current join code; must belong to the same group as `username`.
     *
     * @return [AuthResult.Success], [AuthResult.GroupCodeIncorrect],
     * or [AuthResult.UsernameDoesNotExist].
     */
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
                telegramUserId = person.telegramUserId,
                telegramUsername = person.telegramUsername,
            )
        )
        rotateGroupCodeService(groupId, refreshSplitter = false)
        val pair = issueTokenPair(updated)
        persistRefreshToken(updated, pair.second)
        return AuthResult.Success(pair)
    }

    /**
     * Rotate an access/refresh pair from a still-valid refresh token.
     *
     * The incoming token is hashed (SHA-256, Base64) and looked up; the matching
     * row is deleted before a new pair is issued and persisted.
     *
     * @param refreshToken plaintext refresh JWT from the client.
     *
     * @return new `(access, refresh)` pair, or `null` if the hash is unknown.
     */
    override fun refresh(refreshToken: String): Pair<String, String>? {
        val tokenHash = msgDigest.digest(refreshToken.toByteArray()).let {
            Base64.getEncoder().encodeToString(it)
        }
        val person =
            refreshTokenJpaRepository.findByTokenHash(tokenHash)?.person
        if (person == null) {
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

    /**
     * Verify a JWT and read `username` / `personId` claims.
     *
     * @param token access or refresh JWT signed with [AuthProperties.jwtSecret].
     *
     * @return claim pair, or `null` if verification fails or a claim is missing.
     */
    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? {
        return try {
            val secret = authProperties.jwtSecret
            val issuer = authProperties.issuer

            val algorithm = Algorithm.HMAC256(secret)
            val verifier = JWT.require(algorithm)
                .withIssuer(issuer)
                .build()

            val decodedJWT = verifier.verify(token)

            val username = decodedJWT.getClaim("username").asString()
            val personId = decodedJWT.getClaim("personId").asInt()

            if (username == null || personId == null) {
                log.warn(AppMarkers.AUTH) { "jwt missing claims" }
                return null
            }

            val id = PersonId(personId)
            log.debug(AppMarkers.AUTH) { "jwt verified person=${id.value}" }
            Pair(username, id)
        } catch (_: Exception) {
            log.warn(AppMarkers.AUTH) { "jwt verify failed" }
            null
        }
    }

    private companion object {
        const val REGISTRATION_USERNAME_LOCK_NAMESPACE = 1_128_813_127
    }
}
