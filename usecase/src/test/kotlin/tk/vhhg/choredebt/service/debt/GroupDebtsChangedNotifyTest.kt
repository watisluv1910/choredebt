package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupDebtsChangedNotifyTest {

    private val groups = mutableMapOf<PersonId, GroupId>()
    private val personRepo = MockPersonRepository(groups)
    private val repo = MockDebtRepository(groups, personRepo)
    private val liveUpdates = RecordingGroupDebtsChangedPort()
    private val eachOweService = EachOweService(repo, personRepo, liveUpdates)
    private val splitService = SplitDebtService(eachOweService)
    private val cancelDebt = CancelDebtTransactionService(repo, personRepo, liveUpdates)

    @BeforeTest
    fun setUp() {
        groups.clear()
        repo.clear()
        liveUpdates.clear()
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)
    }

    @Test
    fun eachOweNotifiesAfterSuccessfulWrite() {
        val tx = eachOweService(PersonId(1), listOf(PersonId(2)), 1000, "test")
        assertTrue(tx != null && tx.body.isNotEmpty())
        assertEquals(listOf(GroupId(1)), liveUpdates.groupIds)
    }

    @Test
    fun splitNotifiesAfterSuccessfulWrite() {
        val tx = splitService(PersonId(1), listOf(PersonId(2), PersonId(3)), 10000, "test")
        assertTrue(tx != null && tx.body.isNotEmpty())
        assertEquals(listOf(GroupId(1)), liveUpdates.groupIds)
    }

    @Test
    fun eachOweDoesNotNotifyOnZeroAmount() {
        val tx = eachOweService(PersonId(1), listOf(PersonId(2)), 0, "test")
        assertTrue(tx != null && tx.body.isEmpty())
        assertEquals(emptyList(), liveUpdates.groupIds)
    }

    @Test
    fun eachOweDoesNotNotifyOnRollback() {
        repo.failAddDebt = true
        val tx = eachOweService(PersonId(1), listOf(PersonId(2)), 1000, "test")
        assertNull(tx)
        assertEquals(emptyList(), liveUpdates.groupIds)
    }

    @Test
    fun cancelNotifiesAfterSuccessfulWrite() {
        splitService(PersonId(1), listOf(PersonId(2)), 5000, "test")
        liveUpdates.clear()
        assertTrue(cancelDebt(PersonId(1)) != null)
        assertEquals(listOf(GroupId(1)), liveUpdates.groupIds)
    }

    @Test
    fun cancelDoesNotNotifyWhenNothingToCancel() {
        assertNull(cancelDebt(PersonId(1)))
        assertEquals(emptyList(), liveUpdates.groupIds)
    }

    @Test
    fun cancelDoesNotNotifyWhenCallerDoesNotOwnTransaction() {
        splitService(PersonId(2), listOf(PersonId(1)), 5000, "test")
        liveUpdates.clear()
        assertNull(cancelDebt(PersonId(1)))
        assertEquals(emptyList(), liveUpdates.groupIds)
    }
}

private class RecordingGroupDebtsChangedPort : GroupDebtsChangedPort {
    val groupIds = mutableListOf<GroupId>()
    override fun onGroupDebtsChanged(groupId: GroupId) {
        groupIds += groupId
    }
    fun clear() = groupIds.clear()
}
