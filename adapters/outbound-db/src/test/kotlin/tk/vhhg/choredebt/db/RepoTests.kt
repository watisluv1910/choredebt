package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.annotation.Import
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.data.repository.findByIdOrNull
import org.springframework.test.context.TestPropertySource
import tk.vhhg.choredebt.model.*
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.service.debt.CancelDebtTransactionService
import tk.vhhg.choredebt.service.debt.EachOweService
import tk.vhhg.choredebt.service.debt.SplitDebtService
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

@DataJpaTest
@EntityScan
@EnableJpaRepositories
@TestPropertySource(properties = ["spring.flyway.enabled=false"])
@Import(DebtRepositoryImpl::class, PersonRepositoryImpl::class)
class RepoTests(
    @Autowired val debtRepo: DebtRepository,
    @Autowired val personRepo: PersonRepository,
    @Autowired val personJpaRepository: PersonJpaRepository
) {

    @Test
    fun peopleGetInserted() {
        val people = listOf(
            personRepo.create("John", 1),
            personRepo.create("Pou", 1),
            personRepo.create("Mary", 1),
        )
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
        var transactionIdDiff = debtRepo.getLastTransactionId(GroupId(1))
        // Act
        val txSize = SplitDebtService(EachOweService(debtRepo, personRepo)).invoke(
            people[0].id,
            people.map(Person::id),
            3333L,
            ""
        )?.body?.size
        // Assert
        transactionIdDiff = debtRepo.getLastTransactionId(GroupId(1)) - transactionIdDiff
        val balances: List<Balance> = debtRepo.getGroupBalance(people[0].id, GroupId(1))
        assert(transactionIdDiff == 1L)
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
        assert(fullHistory.size == 2)
        assert(
            fullHistory.any {
                        it.person1 == people[0] &&
                        it.person2 == people[1] &&
                        it.amount == 1111L &&
                        it.groupId == GroupId(value = 1) &&
                        it.operationType == OperationType.DEBT &&
                        it.transactionId == 1L &&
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
                        it.transactionId == 1L &&
                        it.reason == "reason" &&
                        it.cancelled == null && !it.hasCorrespondingDebt
            }
        )
        assert(debtRepo.getHistoryAtAndAfter(start.plusSeconds(2), GroupId(1)).isEmpty())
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
            add(name person groupId, ""),
            name,
            GroupId(groupId),
            username = "",
            dative = name
        )
    }
}
