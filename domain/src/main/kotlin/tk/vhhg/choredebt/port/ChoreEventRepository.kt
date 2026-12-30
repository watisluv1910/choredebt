package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.ChoreEvent
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreLeaderboardEntry
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant

/**
 * Persistence port for chore assignment events.
 *
 * Application services use this contract to insert, update, and query
 * [ChoreEvent]s; adapters implement it against storage.
 * An event is [open][ChoreEvent.isOpen] while
 * [completedAt][ChoreEvent.completedAt] is `null`.
 *
 */
interface ChoreEventRepository {

    /**
     * Persist a new assignment event.
     *
     * @param event event to insert; adapters assign its [id][ChoreEvent.id].
     *
     * @return stored event with its assigned id.
     */
    fun insert(event: ChoreEvent): ChoreEvent

    /**
     * Persist changes to an existing event.
     *
     * @param event event to store, including its id.
     *
     * @return stored event.
     */
    fun update(event: ChoreEvent): ChoreEvent

    /**
     * Load one event by id.
     *
     * @param eventId event to load.
     *
     * @return the event, or `null` if it does not exist.
     */
    fun find(eventId: ChoreEventId): ChoreEvent?

    /**
     * Locked read of one event, for concurrent take-over and completion.
     *
     * @param eventId event to lock.
     *
     * @return the event, or `null` if it does not exist.
     */
    fun lock(eventId: ChoreEventId): ChoreEvent? = find(eventId)

    /**
     * Load the open event for a chore, if any.
     *
     * @param choreId chore whose open assignment is requested.
     *
     * @return the open [ChoreEvent], or `null` if none.
     */
    fun findOpen(choreId: ChoreId): ChoreEvent?

    /**
     * Drop the open event of a chore, if any.
     *
     * @param choreId chore that should no longer have an assignee.
     */
    fun deleteOpen(choreId: ChoreId)

    /**
     * List open events in a group.
     *
     * @param groupId group whose open assignments are requested.
     *
     * @return open events for the group.
     */
    fun listOpen(groupId: GroupId): List<ChoreEvent>

    /**
     * Time of the latest event for a chore.
     *
     * Used to decide whether interval schedules are due.
     *
     * @param choreId chore whose latest event time is requested.
     *
     * @return latest event instant, or `null` if the chore has no events.
     */
    fun latestEventAt(choreId: ChoreId): Instant?

    /**
     * Count completed events for one person on one chore.
     *
     * @param choreId  chore whose completions are counted.
     * @param personId person who completed the chore.
     *
     * @return number of completions.
     */
    fun completionCount(choreId: ChoreId, personId: PersonId): Int

    /**
     * Build the completion leaderboard for a group.
     *
     * @param groupId group whose leaderboard is requested.
     *
     * @return [ChoreLeaderboardEntry] rows for the group.
     */
    fun leaderboard(groupId: GroupId): List<ChoreLeaderboardEntry>
}
