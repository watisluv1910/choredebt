package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.toDomain
import tk.vhhg.choredebt.db.entity.toEntity
import tk.vhhg.choredebt.model.ChoreEvent
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreLeaderboardEntry
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.ChoreEventRepository
import java.time.Instant
import kotlin.jvm.optionals.getOrNull

/**
 * JPA implementation of [ChoreEventRepository].
 *
 * Maps [ChoreEvent] to `chore_events`. Assignment and completion
 * timestamps are Unix seconds; `lateSeconds` is elapsed seconds, not a clock time.
 *
 */
@Repository
class ChoreEventRepositoryImpl(
    private val eventJpaRepository: ChoreEventJpaRepository,
    private val choreJpaRepository: ChoreJpaRepository,
    private val personJpaRepository: PersonJpaRepository,
) : ChoreEventRepository {

    /**
     * Insert an event, forcing [ChoreEventId] `0` so the database assigns the id.
     *
     * @param event domain event to persist (incoming id is ignored).
     *
     * @return saved event with the generated id.
     */
    override fun insert(event: ChoreEvent): ChoreEvent =
        eventJpaRepository.save(event.copy(id = ChoreEventId(0)).toEntity()).toDomain()

    /**
     * Update an existing event row from the domain snapshot.
     *
     * @param event event whose [ChoreEventId] already exists.
     *
     * @return mapped row after save.
     */
    override fun update(event: ChoreEvent): ChoreEvent =
        eventJpaRepository.save(event.toEntity()).toDomain()

    /**
     * Load one event by id.
     *
     * @param eventId primary key.
     *
     * @return mapped event, or `null` if missing.
     */
    override fun find(eventId: ChoreEventId): ChoreEvent? =
        eventJpaRepository.findById(eventId.value).getOrNull()?.toDomain()

    /**
     * Load one event under a pessimistic write lock.
     *
     * @param eventId primary key.
     *
     * @return mapped event, or `null` if missing.
     */
    override fun lock(eventId: ChoreEventId): ChoreEvent? =
        eventJpaRepository.lockById(eventId.value)?.toDomain()

    /**
     * Open (incomplete) event for a chore, if any.
     *
     * @param choreId chore that may have at most one open event.
     *
     * @return the incomplete event, or `null`.
     */
    override fun findOpen(choreId: ChoreId): ChoreEvent? =
        eventJpaRepository.findByChoreIdAndCompletedAtIsNull(choreId.value)?.toDomain()

    /**
     * Delete the incomplete event of a chore, if any.
     *
     * @param choreId chore whose open event is removed.
     */
    @Transactional
    override fun deleteOpen(choreId: ChoreId) =
        eventJpaRepository.deleteByChoreIdAndCompletedAtIsNull(choreId.value)

    /**
     * Open events in a group, ordered by id ascending.
     *
     * @param groupId owning group.
     *
     * @return incomplete events mapped to [ChoreEvent].
     */
    override fun listOpen(groupId: GroupId): List<ChoreEvent> =
        eventJpaRepository.findByGroupIdAndCompletedAtIsNullOrderByIdAsc(groupId.value).map { it.toDomain() }

    /**
     * Latest assignment instant among all events for the chore.
     *
     * @param choreId chore whose events are scanned.
     *
     * @return max `assignedAt` as [Instant], or `null` if none.
     */
    override fun latestEventAt(choreId: ChoreId): Instant? =
        eventJpaRepository.findLatestAssignedAt(choreId.value)?.let(Instant::ofEpochSecond)

    /**
     * How many completed events this person finished for the chore.
     *
     * @param choreId  chore to count.
     * @param personId `completed_by` person.
     *
     * @return count of rows with a non-null `completedAt`.
     */
    override fun completionCount(choreId: ChoreId, personId: PersonId): Int =
        eventJpaRepository.countByChoreIdAndCompletedByAndCompletedAtIsNotNull(choreId.value, personId.value).toInt()

    /**
     * Per-chore completion leaders among non-archived chores in the group.
     *
     * For each chore, the person with the highest completion count wins; ties prefer
     * the lexicographically earlier person name. When nobody has completed the chore,
     * `personName` is `Пока никто` and `doneCount` is `0`.
     * Entries are then sorted by `doneCount` descending, `choreName` ascending.
     *
     * @param groupId group whose active chores are ranked.
     *
     * @return one [ChoreLeaderboardEntry] per non-archived chore.
     */
    override fun leaderboard(groupId: GroupId): List<ChoreLeaderboardEntry> {
        val chores = choreJpaRepository.findByGroupIdAndArchivedFalseOrderByNameAsc(groupId.value)
        val counts = eventJpaRepository.completionCounts(groupId.value)
            .groupBy { it.choreId }
        val people = personJpaRepository.findByGroupIdOrderByIdAsc(groupId.value).associateBy { it.id }
        return chores.map { chore ->
            val top = counts[chore.id].orEmpty().maxWithOrNull(
                compareBy<CompletionCountRow> { it.doneCount }
                    .thenByDescending { people[it.personId]?.name.orEmpty() }
            )
            ChoreLeaderboardEntry(
                choreName = chore.name,
                personName = top?.personId?.let { people[it]?.name } ?: "Пока никто",
                doneCount = top?.doneCount?.toInt() ?: 0,
            )
        }.sortedWith(compareByDescending<ChoreLeaderboardEntry> { it.doneCount }.thenBy { it.choreName })
    }
}
