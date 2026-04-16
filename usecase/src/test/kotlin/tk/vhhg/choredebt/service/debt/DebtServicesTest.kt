package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.PersonId
import kotlin.test.BeforeTest
import kotlin.test.Test

class DebtServicesTest {

    private val groups = mutableMapOf<PersonId, GroupId>()
    private val personRepo = MockPersonRepository(groups)
    private val repo = MockDebtRepository(groups, personRepo)
    private val cancelDebt = CancelDebtTransactionService(repo, personRepo)
    private val eachOweService = EachOweService(repo, personRepo)
    private val getBalanceService = GetBalanceService(repo, personRepo)
    private val getHistoryService = GetHistoryService(repo, personRepo, 3)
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
