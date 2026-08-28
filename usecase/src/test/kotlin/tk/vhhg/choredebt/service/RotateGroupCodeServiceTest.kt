package tk.vhhg.choredebt.service

import tk.vhhg.choredebt.model.GroupCodeAlphabet
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupCodeChangedPort
import tk.vhhg.choredebt.port.GroupPasswordRepository
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RotateGroupCodeServiceTest {

    private val repo = FakeGroupPasswordRepository()
    private val liveUpdates = RecordingRotateGroupCodePort()
    private val service = RotateGroupCodeService(repo, liveUpdates)

    @BeforeTest
    fun setUp() {
        repo.clear()
        liveUpdates.clear()
    }

    @Test
    fun rotateReturnsNewCodeAndReplacesOld() {
        repo.seed(GroupId(1), "OLDCD")

        val newCode = service(GroupId(1), refreshSplitter = false)

        assertNotEquals("OLDCD", newCode)
        assertEquals(newCode, repo.findByGroupId(GroupId(1)))
        assertEquals(null, repo.findByPassword("OLDCD"))
        assertTrue("OLDCD" !in repo.allPasswords())
    }

    @Test
    fun rotateForwardsRefreshSplitterFlag() {
        repo.seed(GroupId(1), "ABCDE")

        service(GroupId(1), refreshSplitter = true)
        assertEquals(listOf(RecordingRotateGroupCodePort.Call(GroupId(1), true)), liveUpdates.calls)

        liveUpdates.clear()
        service(GroupId(1), refreshSplitter = false)
        assertEquals(listOf(RecordingRotateGroupCodePort.Call(GroupId(1), false)), liveUpdates.calls)
    }

    @Test
    fun rotateFailsWhenGroupPasswordRowMissing() {
        assertFailsWith<IllegalStateException> {
            service(GroupId(99), refreshSplitter = false)
        }
        assertTrue(liveUpdates.calls.isEmpty())
    }
}

private class FakeGroupPasswordRepository : GroupPasswordRepository {
    private val byGroup = mutableMapOf<Int, String>()
    private val byPassword = mutableMapOf<String, Int>()

    fun seed(groupId: GroupId, password: String) {
        byGroup[groupId.value] = password
        byPassword[password] = groupId.value
    }

    fun clear() {
        byGroup.clear()
        byPassword.clear()
    }

    override fun findByPassword(password: String): GroupId? =
        byPassword[password]?.let(::GroupId)

    override fun findByGroupId(groupId: GroupId): String? =
        byGroup[groupId.value]

    override fun findByGroupIdForUpdate(groupId: GroupId): String? =
        byGroup[groupId.value]

    override fun insert(groupId: GroupId, password: String) {
        byGroup[groupId.value] = password
        byPassword[password] = groupId.value
    }

    override fun updatePassword(groupId: GroupId, newPassword: String) {
        val old = byGroup[groupId.value] ?: error("missing group password for $groupId")
        byPassword.remove(old)
        byGroup[groupId.value] = newPassword
        byPassword[newPassword] = groupId.value
    }

    override fun allPasswords(): Set<String> = byPassword.keys.toSet()
}

private class RecordingRotateGroupCodePort : GroupCodeChangedPort {
    data class Call(val groupId: GroupId, val refreshSplitter: Boolean)

    val calls = mutableListOf<Call>()

    override fun onGroupCodeChanged(groupId: GroupId, refreshSplitter: Boolean) {
        calls += Call(groupId, refreshSplitter)
    }

    fun clear() = calls.clear()
}
