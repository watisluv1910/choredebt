package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryPage
import tk.vhhg.choredebt.model.HistoryPageFilter
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant

/**
 * Persistence port for directed debt operations and transaction-grouped history.
 *
 * Application services use this contract to record obligations, load balances,
 * and page history; adapters implement it against storage.
 *
 */
interface DebtRepository {

    /**
     * Load individual history operations at or after `afterDate`.
     *
     * Unlike [getHistoryPage][DebtRepository.getHistoryPage], this
     * returns a flat list of [DebtOperation]s, not grouped transactions.
     *
     * @param afterDate inclusive lower bound on [createdAt][DebtOperation.createdAt].
     * @param groupId   group whose history is requested.
     *
     * @return matching operations.
     */
    fun getHistoryAtAndAfter(
        afterDate: Instant,
        groupId: GroupId
    ): List<DebtOperation>

    /**
     * Load a cursor page of history transactions.
     *
     * Pagination is keyed by `transactionId`, not by individual operations.
     * Operations that share a transaction id are grouped into one
     * [HistoryTransaction][tk.vhhg.choredebt.model.HistoryTransaction].
     * [nextCursor][HistoryPage.nextCursor] is likewise a `transactionId`,
     * or `null` at the end of history. Pages are ordered from newest
     * transaction to oldest.
     *
     * @param groupId group whose history is requested.
     * @param cursor  last `transactionId` from the previous page, or `null` for the first page.
     * @param limit   maximum number of transactions to return.
     *
     * @return page of grouped history plus the next cursor.
     */
    fun getHistoryPage(
        groupId: GroupId,
        cursor: Long?,
        limit: Int,
    ): HistoryPage

    /**
     * Load a cursor page of history transactions that satisfy [filter].
     *
     * Pagination matches [getHistoryPage]. Implementations that do not
     * support server-side filtering may ignore [filter] and return the
     * unfiltered page.
     *
     * @param groupId group whose history is requested.
     * @param cursor  last `transactionId` from the previous page, or `null` for the first page.
     * @param limit   maximum number of transactions to return.
     * @param filter  author, participant, and `createdAt` bounds.
     *
     * @return page of grouped history plus the next cursor.
     */
    fun getFilteredHistoryPage(
        groupId: GroupId,
        cursor: Long?,
        limit: Int,
        filter: HistoryPageFilter,
    ): HistoryPage = getHistoryPage(groupId, cursor, limit)

    /**
     * Load pairwise balances for every member pair in the group.
     *
     * `personId` is the viewer used to order the list so that viewer's
     * obligations appear first. Each [Balance] uses the same id ordering
     * and amount-sign convention as [DebtOperation].
     *
     * @param personId viewer whose debts should be sorted first.
     * @param groupId  group whose balances are requested.
     *
     * @return one [Balance] per unordered pair of group members.
     */
    fun getGroupBalance(personId: PersonId, groupId: GroupId): List<Balance>

    /**
     * Persist one directed obligation.
     *
     * Callers must pass `personId`/`obligorId` ordered so
     * `personId < obligorId` (same as [person1][DebtOperation.person1]/
     * [person2][DebtOperation.person2]).
     *
     * Sign of `amount` encodes who owes whom:
     *
     * - `amount > 0` — obligor owes personId
     *   (`lender = person1`, `obligor = person2`)
     * - `amount < 0` — personId owes obligor
     *   (`lender = person2`, `obligor = person1`)
     *
     * @param personId             lower-id person ([person1][DebtOperation.person1]).
     * @param obligorId            higher-id person ([person2][DebtOperation.person2]).
     * @param amount               signed amount; see the sign convention above.
     * @param reason               reason stored on the operation.
     * @param type                 [OperationType] of this row.
     * @param txId                 [DebtOperation.transactionId]
     * shared by operations in the same split.
     * @param groupId              group that owns the operation.
     * @param createdAt            creation time.
     * @param hasCorrespondingDebt `true` when this row is paired with
     * another operation in the same transaction
     * (a split that both closes an existing
     * balance and opens a new one).
     * @param createdBy            person who recorded the operation, or `null`
     * for automatic fines.
     *
     * @return stored [DebtOperation], or `null` if the write cannot
     * be completed (for example an unknown person).
     */
    fun addDebt(
        personId: PersonId,
        obligorId: PersonId,
        amount: Long,
        reason: String,
        type: OperationType,
        txId: Long,
        groupId: GroupId,
        createdAt: Instant,
        hasCorrespondingDebt: Boolean = false,
        createdBy: PersonId? = null,
    ): DebtOperation?

    /**
     * Serialize writers that read balances before adding operations.
     *
     * The lock is held until the current transaction ends. Implementations
     * without concurrent writers may ignore it.
     *
     * @param groupId group whose balances are about to change.
     */
    fun lockBalances(groupId: GroupId) = Unit

    /**
     * Allocate the next `transactionId` for a group.
     *
     * @param groupId group that will own the new transaction.
     *
     * @return next id ([getLastTransactionId][DebtRepository.getLastTransactionId] plus one).
     */
    fun getNextTransactionId(groupId: GroupId): Long

    /**
     * Highest `transactionId` already stored for a group.
     *
     * @param groupId group whose latest id is requested.
     *
     * @return last transaction id, or `0` if the group has none.
     */
    fun getLastTransactionId(groupId: GroupId): Long

    /**
     * Load every operation of the group's latest transaction.
     *
     * @param groupId group whose latest transaction is requested.
     *
     * @return operations of the last transaction, or empty if none.
     */
    fun getLastTransaction(groupId: GroupId): List<DebtOperation>

    /**
     * Load every operation of the latest transaction that somebody added by hand.
     *
     * @param groupId group whose transaction is requested.
     *
     * @return operations of that transaction without regard to later fines, or empty if none.
     */
    fun getLastManualTransaction(groupId: GroupId): List<DebtOperation> = getLastTransaction(groupId)

    /**
     * Load every operation of one transaction.
     *
     * @param groupId       group that owns the transaction.
     * @param transactionId `transactionId` to load.
     *
     * @return all operations of that transaction, or empty if none.
     */
    fun getTransaction(groupId: GroupId, transactionId: Long): List<DebtOperation>

    /**
     * Delete every operation of a transaction in a group.
     *
     * @param transactionId `transactionId` to remove.
     * @param groupId       group that owns the transaction.
     */
    fun removeTransaction(transactionId: Long, groupId: GroupId)
}
