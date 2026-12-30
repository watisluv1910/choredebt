package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.data.repository.findByIdOrNull
import tk.vhhg.choredebt.model.*
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.debt.CancelDebtTransactionService
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import tk.vhhg.choredebt.testsupport.PostgresDataJpaTest
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

@Import(DebtRepositoryImpl::class, PersonRepositoryImpl::class)
@Suppress("SpringJavaInjectionPointsAutowiringInspection")
class RepoTests(
    @Autowired val debtRepo: DebtRepository,
    @Autowired val personRepo: PersonRepository,
    @Autowired val personJpaRepository: PersonJpaRepository
) : PostgresDataJpaTest() {

    @Test
    fun peopleGetInserted() {
        personRepo.create("John", 1)
        personRepo.create("Pou", 1)
        personRepo.create("Mary", 1)
        val group = personRepo.getPeopleInGroup(GroupId(1))
        assert(group.size == 3)
        assert(group.any {
            it.name == "John" && it.groupId == GroupId(1)
        })
        assert(group.any {
            it.name == "Pou" && it.groupId == GroupId(1)
        })
        assert(group.any {
            it.name == "Mary" && it.groupId == GroupId(1)
        })
    }

    @Test
    fun choreParticipationIsPersistedWithoutResponsibilities() {
        val person = personRepo.create("John", 1)
        assertTrue(personRepo[person.id]?.choresActive == true)

        assertTrue(personRepo.setChoresActive(person.id, false))
        assertFalse(personRepo[person.id]?.choresActive ?: true)
    }

    @Test
    fun operationsGetInserted() {
        val people = listOf(
            personRepo.create("John", 1),
            personRepo.create("Pou", 1),
            personRepo.create("Mary", 1),
        )
        val p1 = personJpaRepository.findByIdOrNull(people[0].id.value) ?: fail(
            "PersonJpaRepo returned null"
        )
        assert(p1.id == people[0].id.value)
        val op = debtRepo.addDebt(
            personId=people[0].id,
            obligorId=people[1].id,
            amount=111L,
            reason="reson",
            type=OperationType.DEBT,
            txId=1,
            groupId=GroupId(1),
            createdAt= Instant.now(),
        ) ?: fail("addDebtReturned null")
        assert(op.reason == "reson")
        val tx = debtRepo.getLastTransaction(GroupId(1))
        assertEquals(1, tx.size)
    }

    @Test
    fun emptyHistoryIsEmpty() {
        assert(debtRepo.getHistoryAtAndAfter(Instant.now(), GroupId(1)).isEmpty())
    }

    @Test
    fun emptyBalancesAreZeroes() {
        // Arrange
        val people = listOf(
            personRepo.create("John", 1),
            personRepo.create("Pou", 1),
            personRepo.create("Mary", 1),
        )
        // Act
        val balances: List<Balance> = debtRepo.getGroupBalance(people[0].id, GroupId(1))
        // Assert
        assert(balances.containsAll(listOf(
            Balance(
                person1 = people[0],
                person2 = people[1],
                amount = 0
            ), Balance(
                person1 = people[0],
                person2 = people[2],
                amount = 0
            ), Balance(
                person1 = people[1],
                person2 = people[2],
                amount = 0
            )
        )))
    }

    @Test
    fun hasBothEmptyAndNonEmptyBalances() {
        // Arrange
        val people = listOf(
            personRepo.create("John", 1),
            personRepo.create("Pou", 1),
            personRepo.create("Mary", 1),
        )
        val lastTxBefore = debtRepo.getLastTransactionId(GroupId(1))
        // Act
        val txSize = SplitDebtService(EachOweService(debtRepo, personRepo)).invoke(
            people[0].id,
            people.map(Person::id),
            3333L,
            ""
        )?.body?.size
        // Assert
        val lastTxAfter = debtRepo.getLastTransactionId(GroupId(1))
        val balances: List<Balance> = debtRepo.getGroupBalance(people[0].id, GroupId(1))
        assertTrue(lastTxAfter > lastTxBefore)
        assert(txSize == people.size - 1)
        assert(balances == listOf(
            Balance(
                person1 = people[0],
                person2 = people[1],
                amount = 1111
            ), Balance(
                person1 = people[0],
                person2 = people[2],
                amount = 1111
            ), Balance(
                person1 = people[1],
                person2 = people[2],
                amount = 0
            )
        ))
    }

    @Test
    fun debtorChargingCreditorWritesOffExistingDebt() {
        val user1 = personRepo.create("User1", 1)
        val user2 = personRepo.create("User2", 1)
        val eachOwe = EachOweService(debtRepo, personRepo)

        eachOwe(user2.id, listOf(user1.id), 1000L, "loan")
        val afterLoan = debtRepo.getGroupBalance(user1.id, GroupId(1)).find {
            it.person1.id == user1.id && it.person2.id == user2.id
        }
        assertEquals(-1000L, afterLoan?.amount)

        val tx = eachOwe(user1.id, listOf(user2.id), 500L, "groceries")
            ?: fail("write-off transaction was null")
        assertEquals(1, tx.body.size)
        assertEquals(OperationType.RETURN, tx.body[0].operationType)
        assertEquals(500L, tx.body[0].amount)

        val afterGroceries = debtRepo.getGroupBalance(user1.id, GroupId(1)).find {
            it.person1.id == user1.id && it.person2.id == user2.id
        }
        assertEquals(-500L, afterGroceries?.amount)
    }

    @Test
    fun lastTransactionCanOnlyBeRemovedByProperUser() {
        // Arrange
        val people = listOf(
            personRepo.create("John", 1),
            personRepo.create("Pou", 1),
            personRepo.create("Mary", 1),
        )
        val properUser = people[0].id
        val improperUser = people[1].id
        // Act
        SplitDebtService(EachOweService(debtRepo, personRepo)).invoke(
            properUser,
            people.map(Person::id),
            3333L,
            ""
        )
        val lastTransactionId = debtRepo.getLastTransactionId(GroupId(1))
        // Assert
        val cancelService = CancelDebtTransactionService(debtRepo, personRepo)
        assert(cancelService.invoke(improperUser) == null)
        assert(lastTransactionId == debtRepo.getLastTransactionId(GroupId(1)))
        assert(cancelService.invoke(properUser) != null)
        assert(lastTransactionId != debtRepo.getLastTransactionId(GroupId(1)))
    }

    @Test
    fun transactionsInDifferentGroupsDontInterfere() {
        // Arrange
        val people = listOf(
            personRepo.create("John", 1),
            personRepo.create("Pou", 1),
            personRepo.create("Mary", 1),
            personRepo.create("Josh", 2),
        )
        var transactionIdDiff = debtRepo.getLastTransactionId(GroupId(2))
        // Act
        SplitDebtService(EachOweService(debtRepo, personRepo)).invoke(
            people[0].id,
            people.take(3).map(Person::id),
            3333L,
            ""
        )
        // Assert
        transactionIdDiff = debtRepo.getLastTransactionId(GroupId(2)) - transactionIdDiff
        val balances: List<Balance> = debtRepo.getGroupBalance(people[3].id, GroupId(2))
        assert(transactionIdDiff == 0L)
        assert(balances == listOf<Balance>())
    }

    @Test
    fun historyPageGroupsOpsByTransactionAndPagesByTransactionId() {
        val people = listOf(
            personRepo.create("John", 1),
            personRepo.create("Pou", 1),
            personRepo.create("Mary", 1),
        )
        val sameInstant = Instant.parse("2024-01-01T12:00:00Z")
        // Five ops under one transactionId → one history page item
        val sameTxOps = (1..5).map { i ->
            debtRepo.addDebt(
                personId = people[0].id,
                obligorId = people[1].id,
                amount = i * 100L,
                reason = "same-tx",
                type = OperationType.DEBT,
                txId = 7L,
                groupId = GroupId(1),
                createdAt = sameInstant,
            ) ?: fail("addDebt returned null")
        }
        assertEquals(sameTxOps.map { it.id }, sameTxOps.map { it.id }.sorted())

        // Two more transactions (one op each)
        val tx8 = debtRepo.addDebt(
            personId = people[0].id,
            obligorId = people[1].id,
            amount = 10L,
            reason = "tx-8",
            type = OperationType.DEBT,
            txId = 8L,
            groupId = GroupId(1),
            createdAt = sameInstant,
        ) ?: fail("addDebt returned null")
        val tx9 = debtRepo.addDebt(
            personId = people[0].id,
            obligorId = people[1].id,
            amount = 20L,
            reason = "tx-9",
            type = OperationType.DEBT,
            txId = 9L,
            groupId = GroupId(1),
            createdAt = sameInstant,
        ) ?: fail("addDebt returned null")

        val firstPage = debtRepo.getHistoryPage(GroupId(1), cursor = null, limit = 2)
        assertEquals(2, firstPage.items.size)
        assertEquals(listOf(9L, 8L), firstPage.items.map { it.transactionId })
        assertEquals(listOf("tx-9", "tx-8"), firstPage.items.map { it.reason })
        assertEquals(8L, firstPage.nextCursor)
        assertEquals(1, firstPage.items[0].operations.size)
        assertEquals(tx9.id, firstPage.items[0].operations.single().id)
        assertEquals(tx8.id, firstPage.items[1].operations.single().id)

        val secondPage = debtRepo.getHistoryPage(GroupId(1), cursor = firstPage.nextCursor, limit = 2)
        assertEquals(1, secondPage.items.size)
        assertEquals(7L, secondPage.items.single().transactionId)
        assertEquals("same-tx", secondPage.items.single().reason)
        assertEquals(5, secondPage.items.single().operations.size)
        // Ops within a transaction are id ASC
        assertEquals(
            sameTxOps.map { it.id }.sorted(),
            secondPage.items.single().operations.map { it.id },
        )
        assertEquals(null, secondPage.nextCursor)
    }

    @Test
    fun historyPageCursorIgnoresNewerInsertsBetweenPages() {
        val people = listOf(
            personRepo.create("John", 1),
            personRepo.create("Pou", 1),
        )
        val createdAt = Instant.parse("2024-06-01T12:00:00Z")
        val initialTxIds = (1L..4L).map { txId ->
            debtRepo.addDebt(
                personId = people[0].id,
                obligorId = people[1].id,
                amount = txId * 10L,
                reason = "old-$txId",
                type = OperationType.DEBT,
                txId = txId,
                groupId = GroupId(1),
                createdAt = createdAt,
            ) ?: fail("addDebt returned null")
            txId
        }

        val firstPage = debtRepo.getHistoryPage(GroupId(1), cursor = null, limit = 2)
        assertEquals(listOf(4L, 3L), firstPage.items.map { it.transactionId })
        assertEquals(listOf("old-4", "old-3"), firstPage.items.map { it.reason })
        assertEquals(3L, firstPage.nextCursor)

        val newer = debtRepo.addDebt(
            personId = people[0].id,
            obligorId = people[1].id,
            amount = 999L,
            reason = "interleaved-new",
            type = OperationType.DEBT,
            txId = 5L,
            groupId = GroupId(1),
            createdAt = createdAt.plusSeconds(60),
        ) ?: fail("addDebt returned null")
        assertEquals(5L, newer.transactionId)

        val secondPage = debtRepo.getHistoryPage(GroupId(1), cursor = firstPage.nextCursor, limit = 2)
        assertEquals(listOf(2L, 1L), secondPage.items.map { it.transactionId })
        assertEquals(listOf("old-2", "old-1"), secondPage.items.map { it.reason })
        assertEquals(null, secondPage.nextCursor)
        assert(secondPage.items.none { it.transactionId == newer.transactionId })
        assert(
            secondPage.items.none {
                it.transactionId in firstPage.items.map { tx -> tx.transactionId }
            },
        )
        assertEquals(initialTxIds.toSet(), (firstPage.items + secondPage.items).map { it.transactionId }.toSet())

        val refreshedFirst = debtRepo.getHistoryPage(GroupId(1), cursor = null, limit = 2)
        assertEquals(5L, refreshedFirst.items.first().transactionId)
        assertEquals("interleaved-new", refreshedFirst.items.first().reason)
    }

    @Test
    fun historyFiltersByTimeAndContainsNecessaryEntries() {
        // Arrange
        val people = listOf(
            personRepo.create("John", 1),
            personRepo.create("Pou", 1),
            personRepo.create("Mary", 1),
        )
        val start = Instant.now().minusSeconds(1)
        // Act
        SplitDebtService(EachOweService(debtRepo, personRepo)).invoke(
            people[0].id,
            people.map(Person::id),
            3333L,
            "reason"
        )
        // Assert
        val fullHistory = debtRepo.getHistoryAtAndAfter(start, GroupId(1))
        assertEquals(2, fullHistory.size)
        val txId = fullHistory.map { it.transactionId }.distinct().single()
        assert(
            fullHistory.any {
                        it.person1 == people[0] &&
                        it.person2 == people[1] &&
                        it.amount == 1111L &&
                        it.groupId == GroupId(value = 1) &&
                        it.operationType == OperationType.DEBT &&
                        it.transactionId == txId &&
                        it.reason == "reason" &&
                        it.cancelled == null && !it.hasCorrespondingDebt
            }
        )
        assert(
            fullHistory.any {
                        it.person1 == people[0] &&
                        it.person2 == people[2] &&
                        it.amount == 1111L &&
                        it.groupId == GroupId(value = 1) &&
                        it.operationType == OperationType.DEBT &&
                        it.transactionId == txId &&
                        it.reason == "reason" &&
                        it.cancelled == null && !it.hasCorrespondingDebt
            }
        )
        assert(debtRepo.getHistoryAtAndAfter(start.plusSeconds(2), GroupId(1)).isEmpty())
    }

    @Test
    fun filteredHistoryPageAppliesAuthorParticipantAndTimeInSql() {
        val john = personRepo.create("John", 1)
        val pou = personRepo.create("Pou", 1)
        val mary = personRepo.create("Mary", 1)
        val t1 = Instant.parse("2024-05-01T10:00:00Z")
        val t2 = Instant.parse("2024-05-01T11:00:00Z")
        val t3 = Instant.parse("2024-05-01T12:00:00Z")
        val t4 = Instant.parse("2024-05-01T13:00:00Z")
        fun add(txId: Long, obligor: Person, amount: Long, at: Instant) {
            debtRepo.addDebt(
                personId = john.id,
                obligorId = obligor.id,
                amount = amount,
                reason = "tx-$txId",
                type = OperationType.DEBT,
                txId = txId,
                groupId = GroupId(1),
                createdAt = at,
            ) ?: fail("addDebt returned null")
        }
        add(1, pou, 100L, t1)
        add(2, pou, -50L, t2)
        add(3, mary, 200L, t3)
        add(4, pou, 10L, t4)

        val byJohn = debtRepo.getFilteredHistoryPage(
            GroupId(1),
            cursor = null,
            limit = 20,
            filter = HistoryPageFilter(authorId = john.id.value),
        )
        assertEquals(listOf(4L, 3L, 1L), byJohn.items.map { it.transactionId })
        assertEquals(null, byJohn.nextCursor)

        val byPouAuthor = debtRepo.getFilteredHistoryPage(
            GroupId(1),
            cursor = null,
            limit = 20,
            filter = HistoryPageFilter(authorId = pou.id.value),
        )
        assertEquals(listOf(2L), byPouAuthor.items.map { it.transactionId })

        val withMary = debtRepo.getFilteredHistoryPage(
            GroupId(1),
            cursor = null,
            limit = 20,
            filter = HistoryPageFilter(participantIds = setOf(mary.id.value)),
        )
        assertEquals(listOf(3L), withMary.items.map { it.transactionId })

        val midday = debtRepo.getFilteredHistoryPage(
            GroupId(1),
            cursor = null,
            limit = 20,
            filter = HistoryPageFilter(from = t2, toInclusive = t3),
        )
        assertEquals(listOf(3L, 2L), midday.items.map { it.transactionId })

        val firstJohnPage = debtRepo.getFilteredHistoryPage(
            GroupId(1),
            cursor = null,
            limit = 2,
            filter = HistoryPageFilter(authorId = john.id.value),
        )
        assertEquals(listOf(4L, 3L), firstJohnPage.items.map { it.transactionId })
        assertEquals(3L, firstJohnPage.nextCursor)

        val secondJohnPage = debtRepo.getFilteredHistoryPage(
            GroupId(1),
            cursor = firstJohnPage.nextCursor,
            limit = 2,
            filter = HistoryPageFilter(authorId = john.id.value),
        )
        assertEquals(listOf(1L), secondJohnPage.items.map { it.transactionId })
        assertEquals(null, secondJohnPage.nextCursor)
    }

    @Test
    fun storedAuthorOwnsNegativeOperationsAndFinesHaveNone() {
        val john = personRepo.create("John", 1)
        val pou = personRepo.create("Pou", 1)
        EachOweService(debtRepo, personRepo)(john.id, listOf(pou.id), -500L, "returned")
        debtRepo.addDebt(
            personId = john.id,
            obligorId = pou.id,
            amount = 200L,
            reason = "fine",
            type = OperationType.CHORE,
            txId = debtRepo.getNextTransactionId(GroupId(1)),
            groupId = GroupId(1),
            createdAt = Instant.now(),
        ) ?: fail("addDebt returned null")

        fun reasonsBy(person: Person) = debtRepo.getFilteredHistoryPage(
            GroupId(1),
            cursor = null,
            limit = 20,
            filter = HistoryPageFilter(authorId = person.id.value),
        ).items.map { it.reason }

        assertEquals(listOf("returned"), reasonsBy(john))
        assertEquals(emptyList(), reasonsBy(pou))
        assertEquals(null, debtRepo.getLastTransaction(GroupId(1)).single().author)
        assertEquals("returned", debtRepo.getLastManualTransaction(GroupId(1)).single().reason)
        assertEquals(emptyList(), debtRepo.getLastManualTransaction(GroupId(77)))
    }

    @Test
    fun doesNotAllowNonExistentIdsAndRollsBackCorrectly() {
        val people = listOf(
            personRepo.create("John", 1),
            personRepo.create("Pou", 1),
            personRepo.create("Mary", 1),
            personRepo.create("Josh", 2),
        )
        val start = Instant.now()
        val nextId = PersonId(people.maxBy { it.id }.id.value + 1)
        // Act
        val tx = SplitDebtService(EachOweService(debtRepo, personRepo)).invoke(
            people[0].id,
            people.map(Person::id) + listOf(nextId),
            3333L,
            ""
        )
        // Assert
        assert(tx == null)
        assert(debtRepo.getHistoryAtAndAfter(start, GroupId(1)).isEmpty())
    }


    private infix fun String.person(groupId: Int) = Person(
        PersonId(0),
        this,
        GroupId(groupId),
        username = "",
        dative = this
    )

    private fun PersonRepository.create(name: String, groupId: Int): Person {
        return Person(
            add(name person groupId),
            name,
            GroupId(groupId),
            username = "",
            dative = name
        )
    }
}
