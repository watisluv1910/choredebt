package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreResponsibility
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId

/**
 * Persistence port for chores and per-person [ChoreResponsibility] rows.
 *
 * Application services use this contract to manage the catalog and who is
 * responsible for each chore; adapters implement it against storage.
 *
 */
interface ChoreRepository {
    /**
     * Persist a new chore.
     *
     * @param chore chore to insert; adapters assign its [id][Chore.id].
     *
     * @return stored chore with its assigned id.
     */
    fun create(chore: Chore): Chore

    /**
     * Persist changes to an existing chore.
     *
     * @param chore chore to store, including its id.
     *
     * @return stored chore.
     */
    fun update(chore: Chore): Chore

    /**
     * Load one chore by id.
     *
     * @param choreId chore to load.
     *
     * @return the chore, or `null` if it does not exist.
     */
    fun find(choreId: ChoreId): Chore?

    /**
     * Load a chore by its group-unique code.
     *
     * @param groupId group that owns the chore.
     * @param code    [code][Chore.code] to look up.
     *
     * @return the chore, or `null` if none matches.
     */
    fun findByCode(groupId: GroupId, code: String): Chore?

    /**
     * List chores in a group.
     *
     * @param groupId          group whose catalog is requested.
     * @param includeArchived  `true` to include archived chores;
     *                         `false` (the default) lists only active ones.
     *
     * @return chores in the group.
     */
    fun listByGroup(groupId: GroupId, includeArchived: Boolean = false): List<Chore>

    /**
     * Locked read of a chore row, for concurrent assignment.
     *
     * @param choreId chore to lock.
     *
     * @return the chore, or `null` if it does not exist.
     */
    fun lock(choreId: ChoreId): Chore?

    /**
     * Locked read of one responsibility row, for concurrent missed-day increments.
     *
     * @param choreId  chore of the row.
     * @param personId assignee on the row.
     *
     * @return the row, or `null` if it does not exist.
     */
    fun lockResponsibility(choreId: ChoreId, personId: PersonId): ChoreResponsibility? =
        listResponsibilities(choreId).find { it.personId == personId }

    /**
     * List responsibility rows for one chore.
     *
     * @param choreId chore whose responsibilities are requested.
     *
     * @return [ChoreResponsibility] rows for the chore.
     */
    fun listResponsibilities(choreId: ChoreId): List<ChoreResponsibility>

    /**
     * List a person's responsibility rows among chores in a group.
     *
     * @param groupId  group that owns the chores.
     * @param personId person whose rows are requested.
     *
     * @return [ChoreResponsibility] rows for that person in the group.
     */
    fun listResponsibilitiesForPerson(groupId: GroupId, personId: PersonId): List<ChoreResponsibility>

    /**
     * Replace all responsibility rows for a chore with `rows`.
     *
     * @param choreId chore whose rows are replaced.
     * @param rows    new responsibility set.
     */
    fun replaceResponsibilities(choreId: ChoreId, rows: List<ChoreResponsibility>)

    /**
     * Persist one responsibility row.
     *
     * @param row row to store.
     */
    fun saveResponsibility(row: ChoreResponsibility)

    /**
     * Pause or resume every responsibility of a person in the group.
     *
     * `active = false` turns active rows into [paused][ChoreResponsibility.paused]
     * ones; `active = true` brings only paused rows back, so a person never
     * becomes responsible for a chore they were not selected for.
     *
     * @param groupId  group that owns the chores.
     * @param personId person whose rows are updated.
     * @param active   whether the person takes part in chores again.
     *
     * @return number of responsibility rows updated.
     */
    fun setPersonActive(groupId: GroupId, personId: PersonId, active: Boolean): Int
}
