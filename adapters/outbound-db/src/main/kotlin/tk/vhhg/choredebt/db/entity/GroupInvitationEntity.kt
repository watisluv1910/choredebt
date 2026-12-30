package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.GroupInvitation
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant

/**
 * JPA mapping of [GroupInvitation] onto `group_invitations`.
 *
 * `group_id` is the primary key, so a group has one invitation at a time.
 * `expires_at` is Unix seconds.
 *
 */
@Entity
@Table(name = "group_invitations")
class GroupInvitationEntity(
    @Id
    @Column(name = "group_id")
    val groupId: Int,

    @Column(name = "token", nullable = false)
    val token: String,

    @Column(name = "created_by", nullable = false)
    val createdBy: Int,

    @Column(name = "expires_at", nullable = false)
    val expiresAt: Long,
)

/**
 * Maps this row to [GroupInvitation].
 *
 * @return domain invitation with `expiresAt` rebuilt from Unix seconds.
 */
fun GroupInvitationEntity.toDomain() = GroupInvitation(
    token = token,
    groupId = GroupId(groupId),
    createdBy = PersonId(createdBy),
    expiresAt = Instant.ofEpochSecond(expiresAt),
)
