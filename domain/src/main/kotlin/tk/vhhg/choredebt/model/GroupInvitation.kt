package tk.vhhg.choredebt.model

import java.time.Instant

/**
 * Represents a link that lets people join a group.
 *
 * A group has at most one invitation. It works for everybody who opens it until
 * `expiresAt` or until a member replaces it. Fields:
 *
 * - `token` – unguessable part of the link.
 * - `createdBy` – member whose name is shown on the invitation page.
 *
 */
data class GroupInvitation(
    val token: String,
    val groupId: GroupId,
    val createdBy: PersonId,
    val expiresAt: Instant,
)
