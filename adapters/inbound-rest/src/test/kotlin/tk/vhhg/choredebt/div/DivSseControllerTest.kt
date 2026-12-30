package tk.vhhg.choredebt.div

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.server.ResponseStatusException
import tk.vhhg.choredebt.div.sse.SseHub
import tk.vhhg.choredebt.model.AuthResult
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryPage
import tk.vhhg.choredebt.model.HistoryTransaction
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.Theme
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.ThemeRepository
import tk.vhhg.choredebt.service.GetGroupPasswordService
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.GetThemesService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.debt.GetHistoryTransactionService
import tk.vhhg.choredebt.service.debt.GetLatestHistoryTransactionService
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.time.ZoneOffset

class DivSseControllerTest {

    private val me = Person(PersonId(1), "Me", GroupId(1), dative = "me", username = "me")
    private val alice = Person(PersonId(2), "Alice", GroupId(1), dative = "alice", username = "alice")
    private val members = listOf(me, alice)

    private fun harness() = Harness()

    private fun emptyThemes() = GetThemesService(object : ThemeRepository {
        override fun findAll(): List<Theme> = emptyList()
    })

    private fun factory(
        personRepo: PersonRepository,
        debtRepo: DebtRepository,
    ) = DebtsCardFactory(
        getBalanceService = GetBalanceService(debtRepo, personRepo),
        getGroupService = GetGroupService(personRepo),
        getLatestHistoryTransactionService = GetLatestHistoryTransactionService(debtRepo),
        getHistoryTransactionService = GetHistoryTransactionService(debtRepo),
        getGroupPasswordService = GetGroupPasswordService(personRepo),
        getThemesService = emptyThemes(),
    )

    private inner class Harness {
        val personRepo = FakeSsePersonRepository().apply {
            person = me
            people = members
        }
        val debtRepo = FakeSseDebtRepository(emptyList(), personRepo)
        val factory = factory(personRepo, debtRepo)
        val hub = RecordingSseHub()
        val controller = DivController(
            authRepository = FakeSseAuthRepository("me" to me.id),
            sseHub = hub,
            cardsFactory = factory,
        )
    }

    private fun cardJson(s: String) = JsonMapper.builder().build().readTree(s)

    @Test
    fun testSseUnauthorizedWithoutToken() {
        val ex = assertFailsWith<ResponseStatusException> {
            harness().controller.sse(null, "1.0")
        }
        assertEquals(HttpStatus.UNAUTHORIZED, ex.statusCode)
    }

    @Test
    fun testSseUnauthorizedWithInvalidToken() {
        val h = harness()
        val c = DivController(
            authRepository = FakeSseAuthRepository(user = null),
            sseHub = h.hub,
            cardsFactory = h.factory,
        )
        val ex = assertFailsWith<ResponseStatusException> {
            c.sse("Bearer bad-token", "1.0")
        }
        assertEquals(HttpStatus.UNAUTHORIZED, ex.statusCode)
        assertEquals(0, h.hub.size(me.id))
    }

    @Test
    fun testSseConnectsAndSendsSnapshot() {
        val h = harness()
        val entity = h.controller.sse("Bearer some-token", "1.0")
        assertEquals(HttpStatus.OK, entity.statusCode)
        assertEquals("no", entity.headers.getFirst("X-Accel-Buffering"))
        assertTrue(
            entity.headers.contentType?.includes(MediaType.TEXT_EVENT_STREAM) == true,
            "expected text/event-stream, got ${entity.headers.contentType}",
        )
        assertNotNull(entity.body)
        assertEquals(1, h.hub.size(me.id))
        assertEquals(1, h.hub.sent.size)
        assertEquals("snapshot", h.hub.sent[0].second)
        val json = cardJson(h.hub.sent[0].third)
        val cards = json.get("cards")
        assertNotNull(cards)
        for (id in listOf("debtsCard", "splitterWidget", "nav", "profileCard")) {
            assertTrue(cards.has(id), "missing $id in snapshot")
            val card = cardJson(cards.get(id).asString())
            assertTrue(card.has("card"), "missing card key in $id")
            assertTrue(card.has("templates"), "missing templates key in $id")
        }
        assertEquals(json.get("latestTransactionId").longValue(), -1L)
        assertFalse(json.get("latestHistoryJson").isNull)
    }

    @Test
    fun testSseSnapshotFailureUnregistersEmitter() {
        val personRepo = object : FakeSsePersonRepository() {
            override fun get(personId: PersonId): Person? = throw IllegalStateException("db down")
        }.apply {
            person = me
            people = members
        }
        val debtRepo = FakeSseDebtRepository(emptyList(), personRepo)
        val factory = factory(personRepo, debtRepo)
        val hub = SseHub()
        val controller = DivController(
            authRepository = FakeSseAuthRepository("me" to me.id),
            sseHub = hub,
            cardsFactory = factory,
        )
        val ex = assertFailsWith<IllegalStateException> {
            controller.sse("Bearer some-token", "1.0")
        }
        assertEquals("db down", ex.message)
        assertEquals(0, hub.size(me.id))
    }

    @Test
    fun testSnapshotContainsFourParseableCardsAndNullLatestHistoryWhenEmpty() {
        val snapshot = harness().factory.snapshot(me.id, me.username)
        val json = cardJson(snapshot.toJson())
        val cards = json.get("cards")
        assertNotNull(cards)
        for (id in listOf("debtsCard", "splitterWidget", "nav", "profileCard")) {
            assertTrue(cards.has(id), "missing $id in snapshot")
            val card = cardJson(cards.get(id).asString())
            assertTrue(card.has("card"), "missing card key in $id")
            assertTrue(card.has("templates"), "missing templates key in $id")
        }
        val nav = cards.get("nav").asString()
        assertTrue(nav.contains("choredebt://nav?tab=debts"), nav)
        assertTrue(nav.contains("choredebt://nav?tab=history"), nav)
        val profile = cards.get("profileCard").asString()
        assertTrue(profile.contains("logout"), profile)
        assertTrue(
            profile.contains("\"type\":\"download\"") || profile.contains("\"type\": \"download\""),
            profile,
        )
        assertEquals(json.get("latestTransactionId").longValue(), -1L)
        assertFalse(json.get("latestHistoryJson").isNull)
    }

    @Test
    fun testSnapshotIncludesLatestHistoryWhenPresent() {
        val h = harness()
        h.debtRepo.seed(
            DebtOperation(
                id = 7L,
                person1 = me,
                person2 = alice,
                amount = 25L,
                createdAt = Instant.parse("2024-01-01T00:00:00Z"),
                groupId = GroupId(1),
                operationType = OperationType.DEBT,
                transactionId = 1L,
                reason = "coffee",
            )
        )
        val snapshot = h.factory.snapshot(me.id, me.username)
        assertEquals(1L, snapshot.latestTransactionId)
        assertNotNull(snapshot.latestHistoryJson)
        val row = cardJson(snapshot.latestHistoryJson)
        assertTrue(row.has("card") && row.has("templates"))
        assertTrue(row.toString().contains("coffee"))
        assertTrue(row.toString().contains("GMT+0"), row.toString())
        val zoned = h.factory.snapshot(me.id, me.username, ZoneOffset.ofHours(3))
        assertTrue(zoned.latestHistoryJson!!.contains("GMT+3"), zoned.latestHistoryJson)
        val json = cardJson(snapshot.toJson())
        assertEquals(1L, json.get("latestTransactionId").asLong())
        assertFalse(json.get("latestHistoryJson").isNull)
    }
}

private open class FakeSsePersonRepository : PersonRepository {
    var person: Person? = null
    var people: List<Person> = emptyList()
    override fun getPeopleInGroup(groupId: GroupId): List<Person> = people
    override fun get(personId: PersonId): Person? = person
    override fun add(person: Person, passwordHash: String): PersonId = person.id
    override fun getGroupPassword(personId: PersonId): String? = null
}

private class FakeSseDebtRepository(
    initial: List<Balance>,
    private val personRepo: FakeSsePersonRepository,
) : DebtRepository {
    private val net = mutableMapOf<Pair<PersonId, PersonId>, Long>()
    private val operations = mutableListOf<DebtOperation>()
    init {
        for (b in initial) net[b.person1.id to b.person2.id] = b.amount
    }
    fun seed(op: DebtOperation) { operations += op }
    override fun getGroupBalance(personId: PersonId, groupId: GroupId): List<Balance> =
        net.map { (pair, amount) ->
            Balance(
                person1 = personRepo.people.first { it.id == pair.first },
                person2 = personRepo.people.first { it.id == pair.second },
                amount = amount,
            )
        }
    override fun addDebt(
        personId: PersonId,
        obligorId: PersonId,
        amount: Long,
        reason: String,
        type: OperationType,
        txId: Long,
        groupId: GroupId,
        createdAt: Instant,
        hasCorrespondingDebt: Boolean,
        createdBy: PersonId?,
    ): DebtOperation? = null
    override fun getNextTransactionId(groupId: GroupId): Long = 0
    override fun getLastTransactionId(groupId: GroupId): Long =
        operations.filter { it.groupId == groupId }.maxOfOrNull { it.transactionId } ?: 0
    override fun getLastTransaction(groupId: GroupId): List<DebtOperation> {
        val last = getLastTransactionId(groupId)
        return operations.filter { it.groupId == groupId && it.transactionId == last }
    }
    override fun getTransaction(groupId: GroupId, transactionId: Long): List<DebtOperation> =
        operations.filter { it.transactionId == transactionId && it.groupId == groupId }
    override fun getHistoryAtAndAfter(afterDate: Instant, groupId: GroupId) = operations
    override fun getHistoryPage(groupId: GroupId, cursor: Long?, limit: Int): HistoryPage {
        val txIds = operations
            .filter { it.groupId == groupId }
            .map { it.transactionId }
            .distinct()
            .filter { cursor == null || it < cursor }
            .sortedDescending()
        val hasMore = txIds.size > limit
        val kept = if (hasMore) txIds.take(limit) else txIds
        val items = kept.map { txId ->
            val ops = operations.filter { it.transactionId == txId }.sortedBy { it.id }
            val head = ops.first()
            HistoryTransaction(txId, head.reason, head.createdAt, ops)
        }
        return HistoryPage(items, if (hasMore) kept.lastOrNull() else null)
    }
    override fun removeTransaction(transactionId: Long, groupId: GroupId) {}
}

private class FakeSseAuthRepository(private val user: Pair<String, PersonId>?) : AuthRepository {
    override fun login(username: String, password: String): AuthResult = error("")
    override fun register(username: String, password: String, groupPassword: String?): AuthResult = error("")
    override fun restorePassword(username: String, newPassword: String, groupPassword: String): AuthResult =
        error("")
    override fun refresh(refreshToken: String): Pair<String, String>? = null
    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? = user
}
