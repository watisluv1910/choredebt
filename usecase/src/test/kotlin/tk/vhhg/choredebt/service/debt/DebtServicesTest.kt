package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.DebtRules
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.chore.PunishmentService
import java.time.Instant
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DebtServicesTest {

    private val groups = mutableMapOf<PersonId, GroupId>()
    private val personRepo = MockPersonRepository(groups)
    private val repo = MockDebtRepository(groups, personRepo)
    private val cancelDebt = CancelDebtTransactionService(repo, personRepo)
    private val eachOweService = EachOweService(repo, personRepo)
    private val getBalanceService = GetBalanceService(repo, personRepo)
    private val getHistoryService = GetHistoryService(repo, personRepo, 3)
    private val getHistoryPageService = GetHistoryPageService(repo, personRepo)
    private val splitService = SplitDebtService(eachOweService)


    @BeforeTest
    fun setUp() {
        groups.clear()
        repo.clear()
    }

    @Test
    fun testSplitService() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)

        personRepo

        splitService.invoke(
            PersonId(1),
            listOf(PersonId(2), PersonId(3), PersonId(1)),
            10000,
            "test"
        )

        assert(
            repo.getGroupBalance(PersonId(1), GroupId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 3334L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }

        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 3334L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }
    }

    @Test
    fun testEachOweService() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)

        personRepo

        eachOweService.invoke(
            PersonId(1),
            listOf(PersonId(2), PersonId(3), PersonId(1)),
            10000,
            "test"
        )

        assert(
            repo.getGroupBalance(PersonId(1), GroupId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 10000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }

        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 10000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }
    }

    @Test
    fun testSingleSplit() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)

        personRepo

        splitService.invoke(
            PersonId(1),
            listOf(PersonId(2)),
            10000,
            "test"
        )

        assert(
            repo.getGroupBalance(PersonId(1), GroupId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 10000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }

        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 10000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }
    }

    @Test
    fun testSingleEach() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)

        personRepo

        eachOweService.invoke(
            PersonId(1),
            listOf(PersonId(2)),
            10000,
            "test"
        )

        assert(
            repo.getGroupBalance(PersonId(1), GroupId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 10000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }

        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 10000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }
    }

    @Test
    fun testSingleReturn() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)


        splitService.invoke(
            PersonId(1),
            listOf(PersonId(2)),
            5000,
            "test"
        )

        assert(
            repo.getGroupBalance(PersonId(1), GroupId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 5000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }

        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 5000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }

        splitService.invoke(
            PersonId(2),
            listOf(PersonId(1)),
            5000,
            "test"
        )

        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 0L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }
    }

    @Test
    fun testReturnDebt() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)


        val hist1 = splitService.invoke(
            PersonId(1),
            listOf(PersonId(2)),
            5000,
            "test"
        )!!.body
        assert(hist1.size == 1) {
            hist1.joinToString(prefix = "[\n", postfix = "\n]", separator = "\n")
        }
        assert(hist1[0].amount == 5000L)
        assert(hist1[0].operationType == OperationType.DEBT)

        assert(
            repo.getGroupBalance(PersonId(1), GroupId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 5000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }

        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 5000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }

        val hist2 = splitService.invoke(
            PersonId(2),
            listOf(PersonId(1)),
            5500,
            "test"
        )!!.body
        assert(hist2.size == 2) {
            hist2.joinToString(prefix = "[\n", postfix = "\n]", separator = "\n")
        }
        assert(hist2[0].amount == -5000L)
        assert(hist2[0].operationType == OperationType.RETURN)
        assert(hist2[1].amount == -500L)
        assert(hist2[1].operationType == OperationType.DEBT)

        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.let{
                it.amount == -500L
            } ?: false
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }
    }

    @Test
    fun testDebtorChargingCreditorWritesOff() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)

        // user1 owes user2 1000 (user2 charged user1)
        eachOweService.invoke(PersonId(2), listOf(PersonId(1)), 1000, "loan")
        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == -1000L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }

        // user1 paid 500 for user2 and assigns that debt to user2
        val tx = eachOweService.invoke(PersonId(1), listOf(PersonId(2)), 500, "groceries")!!
        assert(tx.body.size == 1) {
            tx.body.joinToString(prefix = "[\n", postfix = "\n]", separator = "\n")
        }
        assert(tx.body[0].operationType == OperationType.RETURN)
        assert(tx.body[0].amount == 500L)

        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == -500L
        ) {
            repo.getGroupBalance(PersonId(1), GroupId(1)).joinToString()
        }
    }

    @Test
    fun testDebtorChargingCreditorWritesOffWhenDebtorHasHigherId() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)

        val user1 = PersonId(2)
        val user2 = PersonId(1)

        eachOweService.invoke(user2, listOf(user1), 1000, "loan")
        assert(
            getBalanceService.invoke(user1).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 1000L
        ) {
            repo.getGroupBalance(user1, GroupId(1)).joinToString()
        }

        val tx = eachOweService.invoke(user1, listOf(user2), 500, "groceries")!!
        assert(tx.body.size == 1) {
            tx.body.joinToString(prefix = "[\n", postfix = "\n]", separator = "\n")
        }
        assert(tx.body[0].operationType == OperationType.RETURN)
        assert(tx.body[0].amount == -500L)

        assert(
            getBalanceService.invoke(user1).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 500L
        ) {
            repo.getGroupBalance(user1, GroupId(1)).joinToString()
        }
    }

    @Test
    fun testHasAllBalances() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)


        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(2)
            }?.amount == 0L
        ) {
            getBalanceService.invoke(PersonId(1)).joinToString(prefix="!")
        }
        assert(
            getBalanceService.invoke(PersonId(1)).find {
                it.person1.id == PersonId(1) && it.person2.id == PersonId(3)
            }?.amount == 0L
        ) {
            getBalanceService.invoke(PersonId(1)).joinToString(prefix = "!!")
        }
    }

    @Test
    fun testCanCancelLastTransaction() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)

        splitService.invoke(
            PersonId(1),
            listOf(PersonId(2)),
            5000,
            "test"
        )
        assert(cancelDebt(PersonId(1)) != null)
        splitService.invoke(
            PersonId(2),
            listOf(PersonId(1)),
            5000,
            "test"
        )
        assert(cancelDebt(PersonId(1)) == null)


    }

    @Test
    fun testNegativeOperationBelongsToItsAuthor() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)

        splitService.invoke(PersonId(1), listOf(PersonId(2)), -5000, "returned")

        assertNull(cancelDebt(PersonId(2)))
        assertNotNull(cancelDebt(PersonId(1)))
    }

    @Test
    fun testAutomaticFineCannotBeCancelled() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)

        assertNotNull(PunishmentService(repo, personRepo)(PersonId(1), PersonId(2), 20_000, "Посуда"))

        assertNull(cancelDebt(PersonId(1)))
        assertNull(cancelDebt(PersonId(2)))
    }

    @Test
    fun testFineDoesNotBlockCancellationOfOwnOperation() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        splitService.invoke(PersonId(1), listOf(PersonId(2)), 1000, "mistake")
        assertNotNull(PunishmentService(repo, personRepo)(PersonId(1), PersonId(2), 20_000, "Посуда"))

        assertNull(cancelDebt(PersonId(2)))
        assertEquals("mistake", cancelDebt(PersonId(1))?.single()?.reason)
        assertEquals(listOf("Посуда"), getHistoryService(PersonId(1), 1L).map { it.reason })
    }

    @Test
    fun testCancelRemovesOnlyTheConfirmedTransaction() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        splitService.invoke(PersonId(1), listOf(PersonId(2)), 1000, "first")
        val confirmed = splitService.invoke(PersonId(1), listOf(PersonId(2)), 2000, "second")!!
            .body.single().transactionId

        assertNotNull(cancelDebt(PersonId(1), confirmed))
        assertNull(cancelDebt(PersonId(1), confirmed))
        assertEquals(listOf("first"), getHistoryService(PersonId(1), 1L).map { it.reason })
    }

    @Test
    fun testStrangersCannotBeCharged() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(2)

        assertNull(eachOweService.invoke(PersonId(1), listOf(PersonId(2), PersonId(3)), 1000, "test"))
        assertTrue(getHistoryService(PersonId(1), 1L).isEmpty())
        assertTrue(getHistoryService(PersonId(3), 1L).isEmpty())
    }

    @Test
    fun testSplitNeedsParticipantsAndCountsThemOnce() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)

        assertNull(splitService.invoke(PersonId(1), emptyList(), 1000, "test"))

        val tx = splitService.invoke(PersonId(1), listOf(PersonId(2), PersonId(2)), 1000, "test")!!
        assertEquals(1, tx.participants)
        assertEquals(1000L, tx.body.single().amount)
    }

    @Test
    fun testNegativeSplitCoversTheWholeAmount() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)

        val tx = splitService.invoke(
            PersonId(1), listOf(PersonId(1), PersonId(2), PersonId(3)), -10_000, "test",
        )!!
        assertEquals(-3334L, tx.eachAmount)
    }

    @Test
    fun testLongReasonIsCut() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)

        val tx = eachOweService.invoke(PersonId(1), listOf(PersonId(2)), 100, "р".repeat(1000))!!
        assertEquals(DebtRules.MAX_REASON_LENGTH, tx.body.single().reason.length)
    }

    @Test
    fun testHistoryWindowIsClamped() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        splitService.invoke(PersonId(1), listOf(PersonId(2)), 1000, "test")

        assertEquals(1, getHistoryService(PersonId(1), Long.MAX_VALUE).size)
        assertEquals(1, getHistoryService(PersonId(1), -5L).size)
    }

    @Test
    fun testHistory() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)


        splitService.invoke(
            PersonId(1),
            listOf(PersonId(2)),
            5000,
            "test"
        )
        val history1 = getHistoryService(PersonId(1), 1L)
        assert(history1.size == 1)
        assert(
            history1[0].reason == "test"
        )
        splitService.invoke(
            PersonId(2),
            listOf(PersonId(1)),
            5500,
            "test2"
        )

        val history = getHistoryService(PersonId(1), 1L)
        assert(history.size == 3)
        assert(
            history[1].reason == "test2" && history[2].reason == "test2"
        )
        assert(history[0].amount == 5000L && history[1].amount == -5000L && history[2].amount == -500L)
        assert(
            history[0].person1.id == PersonId(1) &&
            history[0].person2.id == PersonId(2) &&
            history[1].person1.id == PersonId(1) &&
            history[1].person2.id == PersonId(2) &&
            history[2].person1.id == PersonId(1) &&
            history[2].person2.id == PersonId(2)
        )

    }

    @Test
    fun testHistoryPageEmpty() {
        groups[PersonId(1)] = GroupId(1)
        val page = getHistoryPageService(PersonId(1), cursor = null, limit = 20)
        assert(page.items.isEmpty())
        assert(page.nextCursor == null)
    }

    @Test
    fun testHistoryPageOrdersAndNextCursorUnchanged() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)

        splitService.invoke(PersonId(1), listOf(PersonId(2)), 1000, "a")
        splitService.invoke(PersonId(1), listOf(PersonId(2)), 2000, "b")
        splitService.invoke(PersonId(1), listOf(PersonId(2)), 3000, "c")

        val first = getHistoryPageService(PersonId(1), cursor = null, limit = 2)
        assert(first.items.size == 2)
        assert(first.items[0].reason == "c")
        assert(first.items[0].operations.single().amount == 3000L)
        assert(first.items[1].reason == "b")
        assert(first.items[1].operations.single().amount == 2000L)
        assert(first.nextCursor == first.items.last().transactionId)

        val second = getHistoryPageService(PersonId(1), cursor = first.nextCursor, limit = 2)
        assert(second.items.size == 1)
        assert(second.items[0].reason == "a")
        assert(second.items[0].operations.single().amount == 1000L)
        assert(second.nextCursor == null)
    }

    @Test
    fun testHistoryPageCursorIgnoresNewerInsertsBetweenPages() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)

        splitService.invoke(PersonId(1), listOf(PersonId(2)), 1000, "a")
        splitService.invoke(PersonId(1), listOf(PersonId(2)), 2000, "b")
        splitService.invoke(PersonId(1), listOf(PersonId(2)), 3000, "c")
        splitService.invoke(PersonId(1), listOf(PersonId(2)), 4000, "d")

        val first = getHistoryPageService(PersonId(1), cursor = null, limit = 2)
        assert(first.items.map { it.reason } == listOf("d", "c"))
        assert(first.nextCursor == first.items.last().transactionId)

        splitService.invoke(PersonId(1), listOf(PersonId(2)), 5000, "interleaved-new")

        val second = getHistoryPageService(PersonId(1), cursor = first.nextCursor, limit = 2)
        assert(second.items.map { it.reason } == listOf("b", "a"))
        assert(second.nextCursor == null)
        assert(second.items.none { it.reason == "interleaved-new" })
        assert(
            second.items.none {
                it.transactionId in first.items.map { tx -> tx.transactionId }
            },
        )

        val refreshed = getHistoryPageService(PersonId(1), cursor = null, limit = 2)
        assert(refreshed.items.first().reason == "interleaved-new")
    }

    @Test
    fun testHistoryPageKeepsCancelledOperations() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        val person1 = personRepo[PersonId(1)]
        val person2 = personRepo[PersonId(2)]
        repo.seed(
            DebtOperation(
                id = 10L,
                person1 = person1,
                person2 = person2,
                amount = 500L,
                createdAt = Instant.parse("2024-01-01T00:00:00Z"),
                groupId = GroupId(1),
                operationType = OperationType.DEBT,
                transactionId = 1L,
                reason = "cancelled-op",
                cancelled = 99L,
            )
        )

        val page = getHistoryPageService(PersonId(1), cursor = null, limit = 20)
        assert(page.items.size == 1)
        assert(page.items[0].reason == "cancelled-op")
        assert(page.items[0].operations.single().cancelled == 99L)
        assert(page.nextCursor == null)
    }

    @Test
    fun testDifferentGroups() {
        groups[PersonId(1)] = GroupId(1)
        groups[PersonId(2)] = GroupId(1)
        groups[PersonId(3)] = GroupId(1)
        groups[PersonId(4)] = GroupId(2)
        groups[PersonId(5)] = GroupId(2)
        groups[PersonId(6)] = GroupId(2)

        personRepo

        splitService.invoke(
            PersonId(1),
            listOf(PersonId(2), PersonId(3), PersonId(1)),
            10000,
            "test"
        )

        assert(
            getBalanceService.invoke(PersonId(4)).all {
                it.amount == 0L
            }
        ) {
            getBalanceService.invoke(PersonId(4))
        }
    }
}
