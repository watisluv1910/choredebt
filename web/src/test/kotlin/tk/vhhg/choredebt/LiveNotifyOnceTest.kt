package tk.vhhg.choredebt

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import tk.vhhg.choredebt.db.live.PostgresNotifyLiveUpdates
import tk.vhhg.choredebt.listen.SseLiveUpdateHandler
import tk.vhhg.choredebt.live.LiveUpdateMessage
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.port.GroupChoresChangedPort
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.testsupport.PostgresIntegrationTest
import tk.vhhg.choredebt.web.WebLiveUpdateListener
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@SpringBootTest
class LiveNotifyOnceTest(
    @Autowired val debtsChanged: GroupDebtsChangedPort,
    @Autowired val handler: SseLiveUpdateHandler,
    @Autowired val context: ApplicationContext,
) : PostgresIntegrationTest() {

    @Test
    fun webAndDivListenersAreNotPortBeans() {
        val debtsPorts = context.getBeansOfType(GroupDebtsChangedPort::class.java).values
        val chorePorts = context.getBeansOfType(GroupChoresChangedPort::class.java).values
        assertTrue(debtsPorts.any { it is PostgresNotifyLiveUpdates })
        assertTrue(debtsPorts.none { it is WebLiveUpdateListener })
        assertTrue(chorePorts.none { it is WebLiveUpdateListener })
    }

    @Test
    fun notifyReachesSseHandlerOnce() {
        val before = handler.handleCount.get()
        debtsChanged.onGroupDebtsChanged(GroupId(42_001))
        val deadline = System.currentTimeMillis() + 8_000
        while (handler.handleCount.get() < before + 1 && System.currentTimeMillis() < deadline) {
            Thread.sleep(50)
        }
        assertEquals(before + 1, handler.handleCount.get())
        assertEquals(
            LiveUpdateMessage.Kind.DEBTS,
            LiveUpdateMessage.decode("DEBTS:42001:false")?.kind,
        )
    }
}
