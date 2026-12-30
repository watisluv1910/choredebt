package tk.vhhg.choredebt.div

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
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
import tk.vhhg.choredebt.service.debt.CancelDebtTransactionService
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.debt.GetHistoryPageService
import tk.vhhg.choredebt.service.debt.GetHistoryTransactionService
import tk.vhhg.choredebt.service.debt.GetLatestHistoryTransactionService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.time.ZoneOffset

class DivLiveUpdateListenerTest {

    private val me = Person(PersonId(1), "Me", GroupId(1), dative = "me", username = "me")
    private val alice = Person(PersonId(2), "Alice", GroupId(1), dative = "alice", username = "alice")
    private val bob = Person(PersonId(3), "Bob", GroupId(1), dative = "bob", username = "bob")
    private val members = listOf(me, alice, bob)

    private fun harness(initial: List<Balance> = emptyList()) = Harness(initial)

    private fun emptyThemes() = GetThemesService(object : ThemeRepository {
        override fun findAll(): List<Theme> = emptyList()
    })

    private inner class Harness(initial: List<Balance>) {
        val personRepo = LiveUpdatePersonRepository().apply { people = members }
        val debtRepo = LiveUpdateDebtRepository(initial, personRepo)
        val factory = DebtsCardFactory(
            getBalanceService = GetBalanceService(debtRepo, personRepo),
            getGroupService = GetGroupService(personRepo),
            getLatestHistoryTransactionService = GetLatestHistoryTransactionService(debtRepo),
            getHistoryTransactionService = GetHistoryTransactionService(debtRepo),
            getGroupPasswordService = GetGroupPasswordService(personRepo),
            getThemesService = emptyThemes(),
        )
        val hub = RecordingSseHub()
        val listener = DivLiveUpdateListener(
            getGroupService = GetGroupService(personRepo),
            cardsFactory = factory,
            sseHub = hub,
        )
        val eachOwe = EachOweService(debtRepo, personRepo, listener::onGroupDebtsChanged)
        val split = SplitDebtService(eachOwe)
        val cancel = CancelDebtTransactionService(debtRepo, personRepo, listener::onGroupDebtsChanged)
        val controller = DebtsDivController(
            authRepository = LiveUpdateAuthRepository("me" to me.id),
            getGroupService = GetGroupService(personRepo),
            splitDebtService = split,
            eachOweService = eachOwe,
            getHistoryPageService = GetHistoryPageService(debtRepo, personRepo),
            cardsFactory = factory,
        )
    }

    private fun cardJson(s: String) = JsonMapper.builder().build().readTree(s)

    private fun assertDebtsUpdate(json: String, expectedLatestId: Long?, expectedReason: String? = null) {
        val node = cardJson(json)
        assertTrue(node.has("debtsCard"), "missing debtsCard: $json")
        assertFalse(node.has("splitterWidget"), "splitterWidget must not be in debts.update: $json")
        assertFalse(node.has("nav"), "nav must not be in debts.update: $json")
        assertFalse(node.has("cards"), "snapshot cards map must not be in debts.update: $json")
        val card = cardJson(node.get("debtsCard").asString())
        assertTrue(card.has("card") && card.has("templates"), "debtsCard is not {templates,card}: $json")
        if (expectedLatestId == null) {
            assertTrue(node.get("latestTransactionId").isNull, json)
            assertTrue(node.get("latestHistoryJson").isNull, json)
        } else {
            assertEquals(expectedLatestId, node.get("latestTransactionId").asLong())
            val row = cardJson(node.get("latestHistoryJson").asString())
            assertTrue(row.has("card") && row.has("templates"), "latestHistoryJson is not {templates,card}")
            if (expectedReason != null) {
                assertTrue(row.toString().contains(expectedReason), row.toString())
            }
        }
    }

    @Test
    fun listenerSendsDebtsUpdateToMembersWithEmittersAndSkipsTheRest() {
        val h = harness()
        h.hub.register(me.id, SseEmitter(0L))
        h.hub.register(alice.id, SseEmitter(0L))
        h.debtRepo.seed(
            DebtOperation(
                id = 9L,
                person1 = me,
                person2 = alice,
                amount = 40L,
                createdAt = Instant.parse("2024-01-01T00:00:00Z"),
                groupId = GroupId(1),
                operationType = OperationType.DEBT,
                transactionId = 1L,
                reason = "coffee",
            )
        )
        h.listener.onGroupDebtsChanged(GroupId(1))
        val byPerson = h.hub.sent.associate { it.first to it }
        assertEquals(setOf(me.id, alice.id, bob.id), byPerson.keys)
        assertTrue(h.hub.sent.all { it.second == "debts.update" })
        for (event in h.hub.sent) {
            assertDebtsUpdate(event.third, expectedLatestId = 1L, expectedReason = "coffee")
        }
        assertEquals(1, h.hub.size(me.id))
        assertEquals(1, h.hub.size(alice.id))
        assertEquals(0, h.hub.size(bob.id))
    }

    @Test
    fun debtsUpdateRendersLatestHistoryPerEmitterTimezone() {
        val h = harness()
        h.hub.register(me.id, SseEmitter(0L), ZoneOffset.ofHours(3))
        h.hub.register(alice.id, SseEmitter(0L), ZoneOffset.ofHours(-5))
        h.debtRepo.seed(
            DebtOperation(
                id = 9L,
                person1 = me,
                person2 = alice,
                amount = 40L,
                createdAt = Instant.parse("2024-05-01T14:30:00Z"),
                groupId = GroupId(1),
                operationType = OperationType.DEBT,
                transactionId = 1L,
                reason = "coffee",
            )
        )
        h.listener.onGroupDebtsChanged(GroupId(1))
        val meJson = h.hub.sent.single { it.first == me.id }.third
        val aliceJson = h.hub.sent.single { it.first == alice.id }.third
        assertTrue(meJson.contains("17:30 GMT+3"), meJson)
        assertTrue(aliceJson.contains("09:30 GMT-5"), aliceJson)
    }

    @Test
    fun eachOweFansOutDebtsUpdateWithoutSplitter() {
        val h = harness()
        h.hub.register(me.id, SseEmitter(0L))
        h.hub.register(alice.id, SseEmitter(0L))
        val tx = h.eachOwe(me.id, listOf(alice.id), 1000, "lunch")
        assertNotNull(tx)
        assertTrue(tx.body.isNotEmpty())
        val latest = h.factory.latestHistory(GroupId(1))
        assertNotNull(latest)
        val meEvents = h.hub.sent.filter { it.first == me.id }
        val aliceEvents = h.hub.sent.filter { it.first == alice.id }
        assertEquals(1, meEvents.size)
        assertEquals(1, aliceEvents.size)
        assertEquals("debts.update", meEvents[0].second)
        assertDebtsUpdate(meEvents[0].third, expectedLatestId = latest.first, expectedReason = "lunch")
        assertDebtsUpdate(aliceEvents[0].third, expectedLatestId = latest.first, expectedReason = "lunch")
        val meCard = cardJson(cardJson(meEvents[0].third).get("debtsCard").asString()).toString()
        assertTrue(meCard.contains("Alice должен me 10,00"), meCard)
    }

    @Test
    fun rollbackDoesNotEmitDebtsUpdate() {
        val h = harness()
        h.hub.register(me.id, SseEmitter(0L))
        h.debtRepo.failAddDebt = true
        assertNull(h.eachOwe(me.id, listOf(alice.id), 1000, "lunch"))
        assertEquals(emptyList(), h.hub.sent)
    }

    @Test
    fun commandSplitFansOutDebtsUpdate() {
        val h = harness()
        h.hub.register(me.id, SseEmitter(0L))
        h.hub.register(alice.id, SseEmitter(0L))
        val patch = h.controller.command(
            "split/amount/60/reason/taxi/names/Alice",
            "Bearer some-token",
            "1.0",
        )
        assertTrue(patch.contains("\"changes\"") || patch.contains("patch"), patch)
        val latest = h.factory.latestHistory(GroupId(1))
        assertNotNull(latest)
        val meEvents = h.hub.sent.filter { it.first == me.id && it.second == "debts.update" }
        val aliceEvents = h.hub.sent.filter { it.first == alice.id && it.second == "debts.update" }
        assertEquals(1, meEvents.size)
        assertEquals(1, aliceEvents.size)
        assertDebtsUpdate(meEvents[0].third, expectedLatestId = latest.first, expectedReason = "taxi")
        assertFalse(cardJson(meEvents[0].third).has("splitterWidget"))
    }

    @Test
    fun commandSelectsMembersByIdAndKeepsReasonsThatLookLikeKeys() {
        val h = harness()
        h.controller.command("split/amount/60/reason/amount/ids/${alice.id.value},", "Bearer some-token", "1.0")
        val latest = h.debtRepo.getLastTransaction(GroupId(1)).single()
        assertEquals("amount", latest.reason)
        assertEquals(6000L, latest.amount)
        assertEquals(alice.id, latest.person2.id)
    }

    @Test
    fun commandWithoutKnownMembersIsBadRequest() {
        val h = harness()
        listOf("split/amount/60/reason/taxi/ids/", "each/amount/60/reason/taxi/names/Nobody").forEach { body ->
            val error = assertFailsWith<ResponseStatusException> {
                h.controller.command(body, "Bearer some-token", "1.0")
            }
            assertEquals(HttpStatus.BAD_REQUEST, error.statusCode)
        }
    }

    @Test
    fun commandWithHugeAmountIsBadRequest() {
        val error = assertFailsWith<ResponseStatusException> {
            harness().controller.command("split/amount/1e999999999/reason/x/ids/2,", "Bearer some-token", "1.0")
        }
        assertEquals(HttpStatus.BAD_REQUEST, error.statusCode)
    }

    @Test
    fun copiedAmountHasNoExponent() {
        val h = harness(listOf(Balance(me, alice, -1_234_567_890L)))
        val card = h.factory.debtsCard(me.id)
        assertTrue(card.contains("12345678.90"), card)
    }

    @Test
    fun cancelToEmptySendsNullLatestHistory() {
        val h = harness()
        h.hub.register(me.id, SseEmitter(0L))
        assertNotNull(h.eachOwe(me.id, listOf(alice.id), 500, "temp"))
        h.hub.sent.clear()
        assertNotNull(h.cancel(me.id))
        val meEvents = h.hub.sent.filter { it.first == me.id }
        assertEquals(1, meEvents.size)
        assertEquals("debts.update", meEvents[0].second)
        assertDebtsUpdate(meEvents[0].third, expectedLatestId = -1)
    }

    @Test
    fun profileUpdateOnRestoreOmitsSplitter() {
        val h = harness()
        h.personRepo.groupPassword = "ROTATED"
        h.hub.register(me.id, SseEmitter(0L))
        h.hub.register(alice.id, SseEmitter(0L))

        h.listener.onGroupCodeChanged(GroupId(1), refreshSplitter = false)

        val events = h.hub.sent.filter { it.second == "profile.update" }
        assertEquals(3, events.size)
        for ((personId, _, json) in events) {
            val node = cardJson(json)
            assertTrue(node.has("profileCard"), "missing profileCard for $personId: $json")
            assertFalse(node.has("splitterWidget"), "splitterWidget must not be in profile.update: $json")
            val profile = cardJson(node.get("profileCard").asString()).toString()
            assertTrue(profile.contains("ROTATED"), profile)
            val username = h.personRepo.people.first { it.id == personId }.username
            assertTrue(profile.contains(username), "profile for $personId missing username $username")
        }
    }

    @Test
    fun profileUpdateOnJoinIncludesSplitterWithNewMember() {
        val charlie = Person(PersonId(4), "Charlie", GroupId(1), dative = "charlie", username = "charlie")
        val h = harness()
        h.personRepo.people = members + charlie
        h.personRepo.groupPassword = "NEW01"
        h.hub.register(me.id, SseEmitter(0L))

        h.listener.onGroupCodeChanged(GroupId(1), refreshSplitter = true)

        val events = h.hub.sent.filter { it.first == me.id && it.second == "profile.update" }
        assertEquals(1, events.size)
        val node = cardJson(events[0].third)
        assertTrue(node.has("profileCard"))
        assertTrue(node.has("splitterWidget"))
        val splitter = cardJson(node.get("splitterWidget").asString()).toString()
        assertTrue(splitter.contains("Charlie"), splitter)
        assertTrue(splitter.contains("Alice"), splitter)
    }

    @Test
    fun profileUpdateSkipsMembersWithoutEmitter() {
        val h = harness()
        h.personRepo.groupPassword = "CODE1"
        h.hub.register(me.id, SseEmitter(0L))

        h.listener.onGroupCodeChanged(GroupId(1), refreshSplitter = false)

        assertEquals(3, h.hub.sent.count { it.second == "profile.update" })
        assertEquals(1, h.hub.size(me.id))
        assertEquals(0, h.hub.size(alice.id))
        assertEquals(0, h.hub.size(bob.id))
    }

    @Test
    fun profileUpdateUsesSameGroupCodeForAllMembers() {
        val h = harness()
        h.personRepo.groupPassword = "SHARED"
        h.hub.register(me.id, SseEmitter(0L))
        h.hub.register(alice.id, SseEmitter(0L))

        h.listener.onGroupCodeChanged(GroupId(1), refreshSplitter = false)

        val codes = h.hub.sent
            .filter { it.second == "profile.update" }
            .map { cardJson(it.third).get("profileCard").asString() }
        assertTrue(codes.all { it.contains("SHARED") })
    }
}

private class LiveUpdatePersonRepository : PersonRepository {
    var people: List<Person> = emptyList()
    var groupPassword: String? = null
    override fun getPeopleInGroup(groupId: GroupId): List<Person> = people.filter { it.groupId == groupId }
    override fun get(personId: PersonId): Person? = people.firstOrNull { it.id == personId }
    override fun add(person: Person, passwordHash: String): PersonId = person.id
    override fun getGroupPassword(personId: PersonId): String? = groupPassword
}

private class LiveUpdateDebtRepository(
    initial: List<Balance>,
    private val personRepo: LiveUpdatePersonRepository,
) : DebtRepository {
    var failAddDebt: Boolean = false
    private val net = mutableMapOf<Pair<PersonId, PersonId>, Long>()
    private val operations = mutableListOf<DebtOperation>()
    private var nextId = 0L
    private var nextTx = 0L
    init {
        for (b in initial) net[b.person1.id to b.person2.id] = b.amount
    }
    fun seed(op: DebtOperation) {
        operations += op
        if (op.id >= nextId) nextId = op.id + 1
        if (op.transactionId >= nextTx) nextTx = op.transactionId + 1
    }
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
    ): DebtOperation? {
        if (failAddDebt) return null
        val minId = minOf(personId, obligorId)
        val maxId = maxOf(personId, obligorId)
        val signed = if (personId < obligorId) amount else -amount
        val key = minId to maxId
        net[key] = (net[key] ?: 0L) + signed
        val op = DebtOperation(
            id = nextId++,
            person1 = personRepo.people.first { it.id == minId },
            person2 = personRepo.people.first { it.id == maxId },
            amount = signed,
            createdAt = createdAt,
            groupId = groupId,
            operationType = type,
            transactionId = txId,
            reason = reason,
        )
        operations += op
        return op
    }
    override fun getNextTransactionId(groupId: GroupId): Long = nextTx++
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
    override fun removeTransaction(transactionId: Long, groupId: GroupId) {
        operations.removeAll { it.transactionId == transactionId }
        net.clear()
    }
}

private class LiveUpdateAuthRepository(private val user: Pair<String, PersonId>?) : AuthRepository {
    override fun login(username: String, password: String): AuthResult = error("")
    override fun register(username: String, password: String, groupPassword: String?): AuthResult = error("")
    override fun restorePassword(username: String, newPassword: String, groupPassword: String): AuthResult =
        error("")
    override fun refresh(refreshToken: String): Pair<String, String>? = null
    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? = user
}
