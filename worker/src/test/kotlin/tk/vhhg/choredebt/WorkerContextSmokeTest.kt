package tk.vhhg.choredebt

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import tk.vhhg.choredebt.testsupport.PostgresIntegrationTest
import tk.vhhg.choredebt.tg.ChoreReminderScheduler
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@SpringBootTest
class WorkerContextSmokeTest(
    @Autowired val scheduler: ChoreReminderScheduler,
    @Autowired val context: ApplicationContext,
) : PostgresIntegrationTest() {

    @Test
    fun schedulerIsPresentAndDivIsOffClasspath() {
        assertNotNull(scheduler)
        assertTrue(
            runCatching { Class.forName("tk.vhhg.choredebt.div.DivController") }.isFailure,
        )
        assertTrue(context.getBeanNamesForType(ChoreReminderScheduler::class.java).isNotEmpty())
        assertTrue(
            context.beanDefinitionNames.none { it.contains("PostgresLiveUpdateSubscriber", ignoreCase = true) },
        )
    }
}
