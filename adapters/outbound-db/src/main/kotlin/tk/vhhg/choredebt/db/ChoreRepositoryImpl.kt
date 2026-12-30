package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.toChore
import tk.vhhg.choredebt.db.entity.toDomain
import tk.vhhg.choredebt.db.entity.toEntity
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreResponsibility
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.ChoreRepository

/**
 * JPA implementation of [ChoreRepository].
 *
 * Maps [Chore] / [ChoreResponsibility] through the `chores`
 * and `chore_responsibilities` tables. Stable `code` values are unique
 * per group.
 *
 */
@Repository
class ChoreRepositoryImpl(
    private val choreJpaRepository: ChoreJpaRepository,
    private val responsibilityJpaRepository: ChoreResponsibilityJpaRepository,
) : ChoreRepository {

    /**
     * Insert a chore, forcing [ChoreId] `0` so the database assigns the id.
     *
     * @param chore domain chore to persist (incoming id is ignored).
     *
     * @return saved chore with the generated id.
     */
    override fun create(chore: Chore): Chore =
        choreJpaRepository.save(chore.copy(id = ChoreId(0)).toEntity()).toChore()

    /**
     * Update an existing chore row from the domain snapshot.
     *
     * @param chore chore whose [ChoreId] already exists.
     *
     * @return mapped row after save.
     */
    override fun update(chore: Chore): Chore =
        choreJpaRepository.save(chore.toEntity()).toChore()

    /**
     * Load one chore by id.
     *
     * @param choreId primary key.
     *
     * @return mapped chore, or `null` if missing.
     */
    override fun find(choreId: ChoreId): Chore? =
        choreJpaRepository.findById(choreId.value).map { it.toChore() }.orElse(null)

    /**
     * Load a chore by its stable group-scoped code.
     *
     * @param groupId owning group.
     * @param code    unique `chores.code` within the group.
     *
     * @return mapped chore, or `null` if missing.
     */
    override fun findByCode(groupId: GroupId, code: String): Chore? =
        choreJpaRepository.findByGroupIdAndCode(groupId.value, code)?.toChore()

    /**
     * List chores in a group, optionally including archived ones, ordered by name.
     *
     * @param groupId          owning group.
     * @param includeArchived  when `false`, only `archived = false` rows are returned.
     *
     * @return chores mapped to [Chore].
     */
    override fun listByGroup(groupId: GroupId, includeArchived: Boolean): List<Chore> {
        val rows = if (includeArchived) {
            choreJpaRepository.findByGroupIdOrderByNameAsc(groupId.value)
        } else {
            choreJpaRepository.findByGroupIdAndArchivedFalseOrderByNameAsc(groupId.value)
        }
        return rows.map { it.toChore() }
    }

    /**
     * Load a chore under a pessimistic write lock.
     *
     * @param choreId primary key.
     *
     * @return mapped chore, or `null` if missing.
     */
    override fun lock(choreId: ChoreId): Chore? =
        choreJpaRepository.lockById(choreId.value)?.toChore()

    /**
     * Load one responsibility row under a pessimistic write lock.
     *
     * @param choreId  chore of the row.
     * @param personId assignee on the row.
     *
     * @return mapped assignment, or `null` if missing.
     */
    override fun lockResponsibility(choreId: ChoreId, personId: PersonId): ChoreResponsibility? =
        responsibilityJpaRepository.lockByChoreAndPerson(choreId.value, personId.value)?.toDomain()

    /**
     * Responsibility rows for one chore.
     *
     * @param choreId chore whose assignments are listed.
     *
     * @return mapped [ChoreResponsibility] rows.
     */
    override fun listResponsibilities(choreId: ChoreId): List<ChoreResponsibility> =
        responsibilityJpaRepository.findByIdChoreId(choreId.value).map { it.toDomain() }

    /**
     * Responsibility rows for one person, limited to chores that belong to `groupId`.
     *
     * Archived chores in the group are included when filtering.
     *
     * @param groupId  group used to constrain chore ids.
     * @param personId assignee.
     *
     * @return that person's responsibilities on chores in the group.
     */
    override fun listResponsibilitiesForPerson(groupId: GroupId, personId: PersonId): List<ChoreResponsibility> {
        val choreIds = listByGroup(groupId, includeArchived = true).map { it.id.value }.toSet()
        return responsibilityJpaRepository.findByIdPersonId(personId.value)
            .filter { it.id.choreId in choreIds }
            .map { it.toDomain() }
    }

    /**
     * Replace every responsibility row for a chore.
     *
     * Deletes existing rows, flushes, then inserts `rows`.
     *
     * @param choreId chore whose assignments are replaced.
     * @param rows    replacement set (may be empty).
     */
    @Transactional
    override fun replaceResponsibilities(choreId: ChoreId, rows: List<ChoreResponsibility>) {
        responsibilityJpaRepository.deleteByIdChoreId(choreId.value)
        responsibilityJpaRepository.flush()
        rows.forEach { responsibilityJpaRepository.save(it.toEntity()) }
    }

    /**
     * Insert or merge a single responsibility row.
     *
     * @param row assignment to persist.
     */
    override fun saveResponsibility(row: ChoreResponsibility) {
        responsibilityJpaRepository.save(row.toEntity())
    }

    /**
     * Pause active rows or resume paused ones for this person in the group.
     *
     * @param groupId  group whose chore assignments are updated.
     * @param personId person whose rows are toggled.
     * @param active   `true` resumes, `false` pauses.
     *
     * @return number of responsibility rows written.
     */
    @Transactional
    override fun setPersonActive(groupId: GroupId, personId: PersonId, active: Boolean): Int {
        val rows = listResponsibilitiesForPerson(groupId, personId)
            .filter { if (active) it.paused else it.active }
        rows.forEach { saveResponsibility(it.copy(active = active, paused = !active)) }
        return rows.size
    }
}
