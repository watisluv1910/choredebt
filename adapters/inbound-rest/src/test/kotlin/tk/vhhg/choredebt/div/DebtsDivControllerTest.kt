package tk.vhhg.choredebt.div

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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

    // One net balance per pair. Convention: amount > 0 => person2 owes person1.
    private val balances = listOf(
        // type 1 (shown): Me owes Alice (amount < 0 => person1 owes person2)
        Balance(person1 = me, person2 = alice, amount = -100),
        // type 2 (hidden): Bob owes Me (amount > 0 => person2 owes person1)
        Balance(person1 = me, person2 = bob, amount = 30),
        // type 3 (hidden): Bob owes Alice (amount > 0 => person2 owes person1)
        Balance(person1 = alice, person2 = bob, amount = 50),
    )

    private fun controller(debtRepo: FakeDebtRepository = defaultDebtRepo()): DebtsDivController {
        val personRepo = FakePersonRepository().apply {
            person = me
            people = members
        }
        return DebtsDivController(
            authRepository = FakeAuthRepository("me" to me.id),
            getBalanceService = GetBalanceService(debtRepo, personRepo),
            getGroupService = GetGroupService(personRepo),
            splitDebtService = SplitDebtService(EachOweService(debtRepo, personRepo)),
            getHistoryService = GetHistoryService(debtRepo, personRepo),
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

    // --- Phase 2: GET /div/debts ---

    @Test
    fun testDebtsEndpointReturnsThreeCards() {
        val res = controller().debts("Bearer some-token", "1.0")
        assertTrue(res.shownDebts.isNotBlank(), "shownDebts is blank")
        assertTrue(res.hiddenDebts.isNotBlank(), "hiddenDebts is blank")
        assertTrue(res.splitterWidget.isNotBlank(), "splitterWidget is blank")
        for (s in listOf(res.shownDebts, res.hiddenDebts, res.splitterWidget)) {
            val node = cardJson(s)
            assertTrue(node.has("card"), "missing card key: $s")
            assertTrue(node.has("templates"), "missing templates key: $s")
        }
    }

    @Test
    fun testShownDebtsCardHasOnlyYouOweRows() {
        val res = controller().debts("Bearer some-token", "1.0")
        val json = cardJson(res.shownDebts).toString()
        assertTrue(json.contains("You owe Alice: 100"), "missing shown row in $json")
        assertTrue(!json.contains("owes you"), "hidden rows leaked into shown: $json")
    }

    @Test
    fun testHiddenDebtsCardHasHiddenRows() {
        val res = controller().debts("Bearer some-token", "1.0")
        val json = cardJson(res.hiddenDebts).toString()
        assertTrue(json.contains("Bob owes you: 30"), "missing type-2 row in $json")
        assertTrue(json.contains("Bob owes Alice: 50"), "missing type-3 row in $json")
        assertTrue(json.contains("div-action://set_variable?name=showHidden"), "missing toggle in $json")
    }

    @Test
    fun testSplitterCardHasMemberSwitches() {
        val res = controller().debts("Bearer some-token", "1.0")
        val json = cardJson(res.splitterWidget).toString()
        for (id in listOf(1, 2, 3)) {
            assertTrue(json.contains("\"is_on_variable\":\"sel_$id\""), "missing switch sel_$id in $json")
        }
        assertTrue(json.contains("choredebt://split"), "missing split action in $json")
    }

    @Test
    fun testDebtsEndpointUnauthorizedWithoutToken() {
        assertFailsWith<ResponseStatusException> {
            controller().debts(null, "1.0")
        }
    }

    // --- Phase 3: POST /div/command ---

    @Test
    fun testSplitCommandCreatesTransaction() {
        val c = controller()
        // Me splits 60 with Alice only -> Me now owes Alice 100 + 60.
        val res = c.command("split/amount/60/reason/lunch/names/Alice", "Bearer some-token", "1.0")
        val shown = cardJson(res.shownDebts).toString()
        assertTrue(shown.contains("You owe Alice: 40"), "split not reflected in $shown")
    }

    @Test
    fun testSplitCommandAcrossMultipleMembers() {
        val c = controller()
        // Me splits 100 with Alice and Bob -> 50 each; Alice's and Bob's obligations to Me grow.
        val res = c.command("split/amount/100/reason/dinner/names/Alice,Bob", "Bearer some-token", "1.0")
        val shown = cardJson(res.shownDebts).toString()
        val hidden = cardJson(res.hiddenDebts).toString()
        assertTrue(shown.contains("You owe Alice: 50"), "alice row wrong in $shown")
        assertTrue(hidden.contains("Bob owes you: 80"), "bob row wrong in $hidden")
    }

    @Test
    fun testSplitCommandUnknownCommandReturnsPageUnchanged() {
        val c = controller()
        val res = c.command("bogus/x/1", "Bearer some-token", "1.0")
        val shown = cardJson(res.shownDebts).toString()
        assertTrue(shown.contains("You owe Alice: 100"), "unknown command changed state: $shown")
    }

    @Test
    fun testSplitCommandInvalidAmountThrows() {
        assertFailsWith<ResponseStatusException> {
            controller().command("split/amount/abc/reason/r/names/Alice", "Bearer some-token", "1.0")
        }
    }

    @Test
    fun testSplitCommandUnauthorizedWithoutToken() {
        assertFailsWith<ResponseStatusException> {
            controller().command("split/amount/1/reason/r/names/Alice", null, "1.0")
        }
    }

    // --- Phase 4: GET /div/history ---

    @Test
    fun testHistoryEndpointReturnsParseableCardsAndCursor() {
        val debtRepo = defaultDebtRepo()
        debtRepo.seed(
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
        debtRepo.seed(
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

        val res = controller(debtRepo).history("Bearer some-token", "1.0", cursor = null, limit = 1L)
        assertEquals(1, res.items.size)
        assertEquals(11L, res.nextCursor)
        val card = cardJson(res.items[0])
        assertTrue(card.has("card"), "missing card: ${res.items[0]}")
        assertTrue(card.has("templates"), "missing templates: ${res.items[0]}")
        val json = card.toString()
        assertTrue(json.contains("Me owes Bob"), "lender/obligor wrong in $json")
        assertTrue(json.contains("taxi"), "reason missing in $json")
        assertTrue(json.contains("50"), "amount missing in $json")
    }

    @Test
    fun testHistoryEndpointUnauthorizedWithoutToken() {
        val ex = assertFailsWith<ResponseStatusException> {
            controller().history(null, "1.0", cursor = null, limit = null)
        }
        assertEquals(HttpStatus.UNAUTHORIZED, ex.statusCode)
    }

    @Test
    fun testHistoryEndpointClampsLimit() {
        val debtRepo = defaultDebtRepo()
        repeat(5) { i ->
            debtRepo.seed(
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
        val res = controller(debtRepo).history("Bearer some-token", "1.0", cursor = null, limit = 0L)
        assertEquals(1, res.items.size)
        assertNotNull(res.nextCursor)
    }

    @Test
    fun testHistoryEndpointIncludesCancelled() {
        val debtRepo = defaultDebtRepo()
        debtRepo.seed(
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
        val res = controller(debtRepo).history("Bearer some-token", "1.0", cursor = null, limit = null)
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

private class FakeAuthRepository(private val user: Pair<String, PersonId>) : AuthRepository {
    override fun login(username: String, password: String): Pair<String, String>? = null
    override fun register(username: String, password: String, groupPassword: String?): Pair<String, String>? = null
    override fun refresh(refreshToken: String): Pair<String, String>? = null
    override fun extractUsernameAndPersonId(token: String): Pair<String, PersonId>? = user
}
