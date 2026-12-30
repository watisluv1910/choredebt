package tk.vhhg.choredebt.model

/**
 * Defines the outcome of accepting a [GroupInvitation].
 */
sealed interface JoinGroupResult {
    /**
     * Represents rejection because the invitation is unknown, replaced, or expired.
     */
    data object InvitationInvalid : JoinGroupResult

    /**
     * Represents rejection because the person shares their current group with others.
     */
    data object GroupNotEmpty : JoinGroupResult

    /**
     * Represents a repeated acceptance by a person who is already in the group.
     */
    data object AlreadyMember : JoinGroupResult

    /**
     * Represents a person who moved to `groupId`.
     */
    data class Joined(val groupId: GroupId) : JoinGroupResult
}
