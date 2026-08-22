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
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryPage
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AuthRepository
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.GetBalanceService
import tk.vhhg.choredebt.service.debt.GetHistoryService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import tools.jackson.databind.json.JsonMapper
import java.time.Instant

class DebtsDivControllerTest {

    private val me = Person(PersonId(1), "Me", GroupId(1), dative = "me", username = "me")
    private val alice = Person(PersonId(2), "Alice", GroupId(1), dative = "alice", username = "alice")
    private val bob = Person(PersonId(3), "Bob", GroupId(1), dative = "bob", username = "bob")
    private val members = listOf(me, alice, bob)

    // Convention: amount > 0 => person2 owes person1.
    private val balances = listOf(
        Balance(person1 = me, person2 = alice, amount = -100), // type 1: Me owes Alice
        Balance(person1 = me, person2 = bob, amount = 30),     // type 2: Bob owes Me
        Balance(person1 = alice, person2 = bob, amount = 50),  // type 3: Bob owes Alice
    )

    private fun harness(debtRepo: FakeDebtRepository = defaultDebtRepo()) = Harness(debtRepo)

    private inner class Harness(val debtRepo: FakeDebtRepository) {
        val personRepo = FakePersonRepository().apply {
            person = me
            people = members
        }
        val factory = DebtsCardFactory(
            getBalanceService = GetBalanceService(debtRepo, personRepo),
            getGroupService = GetGroupService(personRepo),
            getHistoryService = GetHistoryService(debtRepo, personRepo),
        )
        val controller = DebtsDivController(
            authRepository = FakeAuthRepository("me" to me.id),
            getGroupService = GetGroupService(personRepo),
            splitDebtService = SplitDebtService(EachOweService(debtRepo, personRepo)),
            getHistoryService = GetHistoryService(debtRepo, personRepo),
            cardsFactory = factory,
        )
    }

    private fun defaultDebtRepo(): FakeDebtRepository {
        val personRepo = FakePersonRepository().apply {
            person = me
            people = members
        }
        return FakeDebtRepository(balances, personRepo)
    }

    private fun cardJson(s: String) = JsonMapper.builder().build().readTree(s)

    /** POST /div/command must be an empty div-patch ack, not DebtsPageModel. */
    private fun assertEmptyCommandPatch(json: String) {
        val node = cardJson(json)
        assertFalse(node.has("shownDebts"), "must not return DebtsPageModel: $json")
        assertFalse(node.has("hiddenDebts"), "must not return DebtsPageModel: $json")
        assertFalse(node.has("splitterWidget"), "must not return DebtsPageModel: $json")
        assertFalse(node.has("debtsCard"), "must not return card JSON as the command body: $json")
        val patch = node.get("patch")
        assertNotNull(patch, "missing patch object: $json")
        assertTrue(patch.isObject, "patch is not an object: $json")
        val changes = patch.get("changes")
        println(changes.isArray)
        println(changes.size())
        println(changes.get(0))
        println(changes.get(0).get("id"))
        assertTrue(
            changes.isArray && changes.size() == 1 && changes.get(0).get("id").stringValue() == "nonexistent",
            "expected empty changes: $json",
        )
        for (key in listOf("on_applied_actions", "onAppliedActions")) {
            val actions = patch.get(key) ?: continue
            assertTrue(actions.isArray && actions.size() == 0, "expected empty $key: $json")
        }
        for (key in listOf("on_failed_actions", "onFailedActions")) {
            val actions = patch.get(key) ?: continue
            assertTrue(actions.isArray && actions.size() == 0, "expected empty $key: $json")
        }
    }

    // --- DebtsCardFactory (GET /div/debts is gone) ---

    @Test
    fun testDebtsCardAndSplitterAreWellFormed() {
        val h = harness()
        for (s in listOf(h.factory.debtsCard(me.id), h.factory.splitterWidget(me.id))) {
            val node = cardJson(s)
            assertTrue(node.has("card"), "missing card key: $s")
            assertTrue(node.has("templates"), "missing templates key: $s")
        }
    }

    @Test
    fun testDebtsCardMergesShownAndHiddenRows() {
        val json = cardJson(harness().factory.debtsCard(me.id)).toString()
        assertTrue(json.contains("debtsCard"), "missing debtsCard id in $json")
        // type 1 — shown
        assertTrue(json.contains("You owe Alice: 100"), "missing shown (type 1) row in $json")
        // type 2 + 3 — hidden, now in the same card
        assertTrue(json.contains("Bob owes you: 30"), "missing hidden (type 2) row in $json")
        assertTrue(json.contains("Bob owes Alice: 50"), "missing hidden (type 3) row in $json")
        // classification must not flip who owes whom
        assertFalse(json.contains("Alice owes you"), "type-1 row misclassified in $json")
        assertFalse(json.contains("You owe Bob"), "type-2 row misclassified in $json")
        assertFalse(json.contains("Alice owes Bob"), "type-3 row misclassified in $json")
    }

    @Test
    fun testDebtsCardDoesNotDeclareShowHiddenVariable() {
        val json = cardJson(harness().factory.debtsCard(me.id)).toString()
        assertTrue(
            json.contains("div-action://set_variable?name=showHidden"),
            "missing show/hide toggle in $json",
        )
        // Toggle uses an *external* DivVariableController; the card must not declare the variable.
        assertFalse(
            json.contains("\"name\":\"showHidden\""),
            "showHidden must not be declared in the card: $json",
        )
    }

    @Test
    fun testSplitterCardUsesActionDownloadNotCustomScheme() {
        val json = cardJson(harness().factory.splitterWidget(me.id)).toString()
        assertTrue(
            json.contains("split/amount/") && json.contains("/reason/") && json.contains("/names/"),
            "missing DivCommand download path in $json",
        )
        assertTrue(
            json.contains("download") || json.contains("div-action://download"),
            "split submit must be actionDownload in $json",
        )
        assertFalse(json.contains("choredebt://split"), "old custom-scheme action still present: $json")
    }

    @Test
    fun testLatestHistoryReturnsNewestOperationCard() {
        val h = harness()
        h.debtRepo.seed(
            DebtOperation(
                id = 10L,
                person1 = me,
                person2 = alice,
                amount = 100L,
                createdAt = Instant.parse("2024-01-01T00:00:00Z"),
                groupId = GroupId(1),
                operationType = OperationType.DEBT,
                transactionId = 1L,
                reason = "lunch",
            )
        )
        h.debtRepo.seed(
            DebtOperation(
                id = 11L,
                person1 = me,
                person2 = bob,
                amount = -50L,
                createdAt = Instant.parse("2024-01-02T00:00:00Z"),
                groupId = GroupId(1),
                operationType = OperationType.DEBT,
                transactionId = 2L,
                reason = "taxi",
            )
        )
        val latest = h.factory.latestHistory(GroupId(1))
        assertNotNull(latest)
        assertEquals(11L, latest.first)
        val node = cardJson(latest.second)
        assertTrue(node.has("card") && node.has("templates"), "latest history is not a DivKit card")
        val json = node.toString()
        assertTrue(json.contains("taxi"), "reason missing in $json")
        assertTrue(json.contains("Me owes Bob"), "lender/obligor wrong in $json")
        assertFalse(json.contains("lunch"), "latest history must be the newest row, not an older one: $json")
    }

    @Test
    fun testLatestHistoryEmptyGroup() {
        assertNull(harness().factory.latestHistory(GroupId(1)))
    }

    // --- POST /div/command ---

    @Test
    fun testSplitCommandReturnsEmptyPatchAndPersists() {
        val h = harness()
        val patch = h.controller.command(
            "split/amount/60/reason/lunch/names/Alice",
            "Bearer some-token",
            "1.0",
        )
        assertEmptyCommandPatch(patch)
        val json = cardJson(h.factory.debtsCard(me.id)).toString()
        // Starting Me owes Alice 100; Me splits 60 with Alice only → net 40.
        assertTrue(json.contains("You owe Alice: 40"), "split not reflected in $json")
        val latest = h.factory.latestHistory(GroupId(1))
        assertNotNull(latest, "split must produce a latest history row")
        assertTrue(cardJson(latest.second).toString().contains("lunch"), "latest history missing reason")
    }

    @Test
    fun testSplitCommandAcrossMultipleMembers() {
        val h = harness()
        val patch = h.controller.command(
            "split/amount/100/reason/dinner/names/Alice,Bob",
            "Bearer some-token",
            "1.0",
        )
        assertEmptyCommandPatch(patch)
        val json = cardJson(h.factory.debtsCard(me.id)).toString()
        assertTrue(json.contains("You owe Alice: 50"), "alice row wrong in $json")
        assertTrue(json.contains("Bob owes you: 80"), "bob row wrong in $json")
    }

    @Test
    fun testUnknownCommandReturnsEmptyPatchWithoutMutating() {
        val h = harness()
        val patch = h.controller.command("bogus/x/1", "Bearer some-token", "1.0")
        assertEmptyCommandPatch(patch)
        val json = cardJson(h.factory.debtsCard(me.id)).toString()
        assertTrue(json.contains("You owe Alice: 100"), "unknown command changed state: $json")
        assertNull(h.factory.latestHistory(GroupId(1)))
    }

    // TODO: handle invalid amounts more gracefully
    @Test
    fun testSplitCommandInvalidAmountIsBadRequest() {
        val ex = assertFailsWith<ResponseStatusException> {
            harness().controller.command(
                "split/amount/abc/reason/r/names/Alice",
                "Bearer some-token",
                "1.0",
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
    }

    @Test
    fun testSplitCommandUnauthorizedWithoutToken() {
        val ex = assertFailsWith<ResponseStatusException> {
            harness().controller.command("split/amount/1/reason/r/names/Alice", null, "1.0")
        }
        assertEquals(HttpStatus.UNAUTHORIZED, ex.statusCode)
    }

    @Test
    fun testSplitCommandUnauthorizedWithInvalidToken() {
        val h = harness()
        val c = DebtsDivController(
            authRepository = FakeAuthRepository(user = null),
            getGroupService = GetGroupService(h.personRepo),
            splitDebtService = SplitDebtService(EachOweService(h.debtRepo, h.personRepo)),
            getHistoryService = GetHistoryService(h.debtRepo, h.personRepo),
            cardsFactory = h.factory,
        )
        val ex = assertFailsWith<ResponseStatusException> {
            c.command("split/amount/1/reason/r/names/Alice", "Bearer bad-token", "1.0")
        }
        assertEquals(HttpStatus.UNAUTHORIZED, ex.statusCode)
    }

    // --- GET /div/history (still the paging endpoint) ---

    @Test
    fun testHistoryEndpointReturnsParseableCardsAndCursor() {
        val h = harness()
        h.debtRepo.seed(
            DebtOperation(
                id = 10L,
                person1 = me,
                person2 = alice,
                amount = 100L,
                createdAt = Instant.parse("2024-01-01T00:00:00Z"),
                groupId = GroupId(1),
                operationType = OperationType.DEBT,
                transactionId = 1L,
                reason = "lunch",
            )
        )
        h.debtRepo.seed(
            DebtOperation(
                id = 11L,
                person1 = me,
                person2 = bob,
                amount = -50L,
                createdAt = Instant.parse("2024-01-02T00:00:00Z"),
                groupId = GroupId(1),
                operationType = OperationType.DEBT,
                transactionId = 2L,
                reason = "taxi",
            )
        )

        val res = h.controller.history("Bearer some-token", "1.0", cursor = null, limit = 1L)
        assertEquals(1, res.items.size)
        assertEquals(11L, res.nextCursor)
        val card = cardJson(res.items[0])
        assertTrue(card.has("card"), "missing card: ${res.items[0]}")
        assertTrue(card.has("templates"), "missing templates: ${res.items[0]}")
        val json = card.toString()
        assertTrue(json.contains("Me owes Bob"), "lender/obligor wrong in $json")
        assertTrue(json.contains("taxi"), "reason missing in $json")
        assertTrue(json.contains("50"), "amount missing in $json")
        assertTrue(json.contains("2024-01-02 00:00 UTC"), "absolute time missing in $json")
    }

    @Test
    fun testHistoryEndpointUnauthorizedWithoutToken() {
        val ex = assertFailsWith<ResponseStatusException> {
            harness().controller.history(null, "1.0", cursor = null, limit = null)
        }
        assertEquals(HttpStatus.UNAUTHORIZED, ex.statusCode)
    }

    @Test
    fun testHistoryEndpointClampsLimit() {
        val h = harness()
        repeat(5) { i ->
            h.debtRepo.seed(
                DebtOperation(
                    id = i.toLong(),
                    person1 = me,
                    person2 = alice,
                    amount = 10L,
                    createdAt = Instant.parse("2024-01-01T00:00:00Z"),
                    groupId = GroupId(1),
                    operationType = OperationType.DEBT,
                    transactionId = i.toLong(),
                    reason = "op-$i",
                )
            )
        }
        val tooSmall = h.controller.history("Bearer some-token", "1.0", cursor = null, limit = 0L)
        assertEquals(1, tooSmall.items.size)
        assertNotNull(tooSmall.nextCursor)
        val tooLarge = h.controller.history("Bearer some-token", "1.0", cursor = null, limit = 1000L)
        assertEquals(5, tooLarge.items.size)
        assertNull(tooLarge.nextCursor)
    }

    @Test
    fun testHistoryEndpointIncludesCancelled() {
        val h = harness()
        h.debtRepo.seed(
            DebtOperation(
                id = 42L,
                person1 = me,
                person2 = alice,
                amount = 75L,
                createdAt = Instant.parse("2024-01-01T00:00:00Z"),
                groupId = GroupId(1),
                operationType = OperationType.DEBT,
                transactionId = 1L,
                reason = "cancelled-lunch",
                cancelled = 99L,
            )
        )
        val res = h.controller.history("Bearer some-token", "1.0", cursor = null, limit = null)
        assertEquals(1, res.items.size)
        assertNull(res.nextCursor)
        val json = cardJson(res.items[0]).toString()
        assertTrue(json.contains("Cancelled"), "missing cancelled mark in $json")
        assertTrue(json.contains("Alice owes Me"), "owes text missing in $json")
        assertTrue(json.contains("cancelled-lunch"), "reason missing in $json")
    }
}

private class FakePersonRepository : PersonRepository {
    var person: Person? = null
    var people: List<Person> = emptyList()

    override fun getPeopleInGroup(groupId: GroupId): List<Person> = people
    override fun get(personId: PersonId): Person? = person
    override fun add(person: Person, passwordHash: String): PersonId = person.id
    override fun getGroupPassword(personId: PersonId): String? = null
}

/** Stateful fake: addDebt mutates the net balances, so splits are observable via getBalanceService. */
private class FakeDebtRepository(
    initial: List<Balance>,
    private val personRepo: FakePersonRepository,
) : DebtRepository {
    private val net = mutableMapOf<Pair<PersonId, PersonId>, Long>()
    private val operations = mutableListOf<DebtOperation>()
    private var nextId = 0L
    private var nextTx = 0L

    init {
        for (b in initial) net[b.person1.id to b.person2.id] = b.amount
    }

    fun seed(op: DebtOperation) {
        operations += op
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
    ): DebtOperation? {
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
    override fun getLastTransactionId(groupId: GroupId): Long = nextTx - 1
    override fun getLastTransaction(groupId: GroupId): List<DebtOperation> = operations.toList()
    override fun getHistoryAtAndAfter(afterDate: Instant, groupId: GroupId): List<DebtOperation> =
        operations.filter { it.createdAt >= afterDate }
    override fun getHistoryPage(groupId: GroupId, cursor: Long?, limit: Int): HistoryPage {
        val filtered = operations
            .filter { it.groupId == groupId }
            .filter { cursor == null || it.id < cursor }
            .sortedByDescending { it.id }
        val hasMore = filtered.size > limit
        val items = if (hasMore) filtered.take(limit) else filtered
        return HistoryPage(
            items = items,
            nextCursor = if (hasMore) items.lastOrNull()?.id else null,
        )
    }
    override fun removeTransaction(transactionId: Long, groupId: GroupId) {
        operations.removeAll { it.transactionId == transactionId }
    }
}

private class FakeAuthRepository(private val user: Pair<String, PersonId>?) : AuthRepository {
    override fun login(username: String, password: String): Pair<String, String>? = null
    override fun register(username: String, password: String, groupPassword: String?): Pair<String, String>? = null
    override fun refresh(refreshToken: String): Pair<String, String>? = null
    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? = user
}
