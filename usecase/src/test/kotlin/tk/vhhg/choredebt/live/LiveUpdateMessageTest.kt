package tk.vhhg.choredebt.live

import tk.vhhg.choredebt.model.GroupId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LiveUpdateMessageTest {
    @Test
    fun roundTrip() {
        val original = LiveUpdateMessage(LiveUpdateMessage.Kind.MEMBERS, GroupId(9), true)
        assertEquals(original, LiveUpdateMessage.decode(original.encode()))
    }

    @Test
    fun rejectsMalformed() {
        assertNull(LiveUpdateMessage.decode("nope"))
        assertNull(LiveUpdateMessage.decode("DEBTS:x:false"))
    }
}
