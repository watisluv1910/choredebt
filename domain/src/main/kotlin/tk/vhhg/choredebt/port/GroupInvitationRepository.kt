package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.GroupInvitation
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant

/**
 * Persistence port for group invitations.
 *
 * Application services use this contract to show, replace, and accept the
 * single [GroupInvitation] of a group; adapters implement it against storage.
 *
 */
interface GroupInvitationRepository {
    /**
     * Load the still-valid invitation of a group.
     *
     * @param groupId group whose invitation is requested.
     * @param now     current time used to reject expired invitations.
     *
     * @return the invitation, or `null` if none.
     */
    fun findByGroup(groupId: GroupId, now: Instant): GroupInvitation?

    /**
     * Find a still-valid invitation by its token.
     *
     * @param token unguessable part of the link.
     * @param now   current time used to reject expired invitations.
     *
     * @return the invitation, or `null` if it is unknown, replaced, or expired.
     */
    fun findByToken(token: String, now: Instant): GroupInvitation?

    /**
     * Issue a new invitation for a group, replacing any previous one.
     *
     * @param groupId   group people will join.
     * @param createdBy member who invites.
     * @param now       current time used to stamp expiry.
     *
     * @return the newly issued invitation.
     */
    fun issue(groupId: GroupId, createdBy: PersonId, now: Instant): GroupInvitation

    /**
     * Issue an invitation unless the group already has a valid one.
     *
     * Concurrent calls return the same invitation, so every member sees a link
     * that works.
     *
     * @param groupId   group people will join.
     * @param createdBy member who invites if a new one is needed.
     * @param now       current time used to reject expired invitations and to stamp expiry.
     *
     * @return the group's valid invitation.
     */
    fun issueIfAbsent(groupId: GroupId, createdBy: PersonId, now: Instant): GroupInvitation

    /**
     * Remove the invitation of a group, if any.
     *
     * @param groupId group that should no longer be joinable.
     */
    fun revoke(groupId: GroupId)
}
