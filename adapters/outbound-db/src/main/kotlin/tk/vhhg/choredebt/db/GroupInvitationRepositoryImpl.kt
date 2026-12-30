package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.GroupInvitationEntity
import tk.vhhg.choredebt.db.entity.toDomain
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.GroupInvitation
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.GroupInvitationRepository
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import kotlin.jvm.optionals.getOrNull

/**
 * JPA implementation of [GroupInvitationRepository].
 *
 * Stores one row per group on `group_invitations`. Tokens carry [TOKEN_BYTES]
 * random bytes and expire after [INVITATION_TTL_SECONDS].
 *
 */
@Repository
class GroupInvitationRepositoryImpl(
    private val invitationJpaRepository: GroupInvitationJpaRepository,
) : GroupInvitationRepository {
    private val random = SecureRandom()

    /**
     * Load the group's invitation unless it has expired.
     *
     * @param groupId primary key.
     * @param now     clock compared to `expires_at`.
     *
     * @return mapped invitation, or `null`.
     */
    override fun findByGroup(groupId: GroupId, now: Instant): GroupInvitation? =
        invitationJpaRepository.findById(groupId.value).getOrNull().validAt(now)

    /**
     * Load an invitation by link token unless it has expired.
     *
     * @param token `group_invitations.token`.
     * @param now   clock compared to `expires_at`.
     *
     * @return mapped invitation, or `null`.
     */
    override fun findByToken(token: String, now: Instant): GroupInvitation? =
        invitationJpaRepository.findByToken(token).validAt(now)

    /**
     * Write a fresh token over the group's row.
     *
     * @param groupId   group people will join.
     * @param createdBy inviting person.
     * @param now       clock used to compute `expires_at`.
     *
     * @return stored invitation.
     */
    @Transactional
    override fun issue(groupId: GroupId, createdBy: PersonId, now: Instant): GroupInvitation {
        val row = GroupInvitationEntity(
            groupId = groupId.value,
            token = generateToken(),
            createdBy = createdBy.value,
            expiresAt = now.plusSeconds(INVITATION_TTL_SECONDS).epochSecond,
        )
        invitationJpaRepository.replace(row.groupId, row.token, row.createdBy, row.expiresAt)
        return row.toDomain()
    }

    /**
     * Delete the group's row, if any.
     *
     * @param groupId primary key.
     */
    @Transactional
    override fun revoke(groupId: GroupId) = invitationJpaRepository.deleteByGroupId(groupId.value)

    private fun GroupInvitationEntity?.validAt(now: Instant): GroupInvitation? =
        this?.takeIf { it.expiresAt > now.epochSecond }?.toDomain()

    private fun generateToken(): String {
        val bytes = ByteArray(TOKEN_BYTES).also(random::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    companion object {
        /** Lifetime of an invitation, in seconds (`7` days). */
        const val INVITATION_TTL_SECONDS = 7 * 24 * 3600L
        private const val TOKEN_BYTES = 16
    }
}
