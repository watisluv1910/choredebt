package tk.vhhg.choredebt.db

import org.postgresql.jdbc.PgConnection
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import tk.vhhg.choredebt.db.live.PostgresNotifyLiveUpdates
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.GroupChoreSettings
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.ChoreEventRepository
import tk.vhhg.choredebt.port.ChorePenaltyLedger
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.GroupChoreSettingsRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.testsupport.PostgresDataJpaTest
import java.time.Duration
import java.time.LocalDate
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Import(
    DebtRepositoryImpl::class,
    PersonRepositoryImpl::class,
    ChoreRepositoryImpl::class,
    ChoreEventRepositoryImpl::class,
    GroupChoreSettingsRepositoryImpl::class,
    ChorePenaltyLedgerImpl::class,
    PostgresNotifyLiveUpdates::class,
)
@Suppress("SpringJavaInjectionPointsAutowiringInspection")
class MultiInstanceSafetyTest(
    @Autowired val debtRepo: DebtRepository,
    @Autowired val settingsRepo: GroupChoreSettingsRepository,
    @Autowired val personRepo: PersonRepository,
    @Autowired val choreRepo: ChoreRepository,
    @Autowired val eventRepo: ChoreEventRepository,
    @Autowired val ledger: ChorePenaltyLedger,
    @Autowired val notify: PostgresNotifyLiveUpdates,
    @Autowired val jdbcTemplate: JdbcTemplate,
    @Autowired val txManager: PlatformTransactionManager,
) : PostgresDataJpaTest() {

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun skipLockedReturnsNullWhenRowIsHeld() {
        val tx = TransactionTemplate(txManager).apply {
            propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
        }
        val groupId = GroupId(9_001)
        tx.execute { settingsRepo.save(GroupChoreSettings(groupId)) }
        val hold = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder = thread {
            tx.execute {
                assertNotNull(settingsRepo.lockForUpdateSkipLocked(groupId))
                hold.countDown()
                release.await(10, TimeUnit.SECONDS)
            }
        }
        assertTrue(hold.await(10, TimeUnit.SECONDS))
        val skipped = tx.execute { settingsRepo.lockForUpdateSkipLocked(groupId) }
        assertNull(skipped)
        release.countDown()
        holder.join()
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun concurrentNextTransactionIdsAreUnique() {
        val tx = TransactionTemplate(txManager).apply {
            propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
        }
        val ids = Collections.synchronizedList(mutableListOf<Long>())
        val threads = (1..24).map {
            thread {
                tx.execute {
                    ids += debtRepo.getNextTransactionId(GroupId(1))
                }
            }
        }
        threads.forEach { it.join() }
        assertEquals(24, ids.size)
        assertEquals(24, ids.toSet().size)
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun takeOverWaitsForCompletionAndSeesIt() {
        val tx = TransactionTemplate(txManager).apply {
            propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
        }
        val groupId = GroupId(9_003)
        val people = (1..2).map { index ->
            personRepo.add(
                Person(
                    PersonId(0),
                    "race-$index",
                    groupId,
                    dative = "race-$index",
                    username = "race-$index-${System.nanoTime()}",
                ),
            )
        }
        val chore = choreRepo.create(
            Chore(
                id = ChoreId(0),
                groupId = groupId,
                code = "race",
                name = "Race",
                schedule = ChoreSchedule.interval(Duration.ofDays(7)),
            ),
        )
        val event = eventRepo.insert(
            tk.vhhg.choredebt.model.ChoreEvent(
                id = tk.vhhg.choredebt.model.ChoreEventId(0),
                choreId = chore.id,
                groupId = groupId,
                assignedPersonId = people[0],
                assignedAt = java.time.Instant.parse("2026-01-01T00:00:00Z"),
            ),
        )
        val completed = CountDownLatch(1)
        val completion = thread {
            tx.execute {
                val open = eventRepo.lock(event.id)!!
                completed.countDown()
                Thread.sleep(300)
                eventRepo.update(
                    open.copy(completedAt = java.time.Instant.parse("2026-01-02T00:00:00Z"), completedBy = people[0]),
                )
            }
        }
        assertTrue(completed.await(10, TimeUnit.SECONDS))

        val taken = tx.execute {
            tk.vhhg.choredebt.service.chore.TakeChoreEventService(choreRepo, eventRepo, personRepo)(people[1], event.id)
        }
        completion.join()

        assertNull(taken)
        assertEquals(people[0], eventRepo.find(event.id)?.completedBy)
    }

    @Test
    fun penaltyLedgerClaimsOnce() {
        val groupId = GroupId(9_002)
        val personId = personRepo.add(
            Person(
                PersonId(0),
                "ledger",
                groupId,
                dative = "ledger",
                username = "ledger-${System.nanoTime()}",
            ),
        )
        val chore = choreRepo.create(
            Chore(
                id = ChoreId(0),
                groupId = groupId,
                code = "ledger_once",
                name = "Ledger",
                schedule = ChoreSchedule.interval(Duration.ofDays(7)),
            ),
        )
        val event = eventRepo.insert(
            tk.vhhg.choredebt.model.ChoreEvent(
                id = tk.vhhg.choredebt.model.ChoreEventId(0),
                choreId = chore.id,
                groupId = groupId,
                assignedPersonId = personId,
                assignedAt = java.time.Instant.parse("2026-01-01T00:00:00Z"),
            ),
        )
        val today = LocalDate.parse("2026-01-10")
        assertTrue(ledger.tryClaim(event.id, today))
        assertFalse(ledger.tryClaim(event.id, today))
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun notifyIsVisibleOnListenConnection() {
        val dataSource = jdbcTemplate.dataSource!!
        dataSource.connection.use { listen ->
            listen.autoCommit = true
            listen.createStatement().use { it.execute("LISTEN choredebt_live") }
            notify.onGroupDebtsChanged(GroupId(7))
            val notes = listen.unwrap(PgConnection::class.java).getNotifications(5_000)
            assertTrue(notes?.any { it.parameter == "DEBTS:7:false" } == true)
        }
    }
}
