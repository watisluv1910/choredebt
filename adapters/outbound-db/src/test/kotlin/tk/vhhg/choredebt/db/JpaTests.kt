package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.test.context.TestPropertySource
import tk.vhhg.choredebt.db.entity.DebtOperationEntity
import tk.vhhg.choredebt.db.entity.PersonEntity
import java.time.Instant
import kotlin.test.Test

@DataJpaTest
@EntityScan
@EnableJpaRepositories
@TestPropertySource(properties = ["spring.flyway.enabled=false"])
class JpaTests(
    @Autowired val debtJpaRepository: DebtJpaRepository,
    @Autowired val personJpaRepository: PersonJpaRepository
) {

    @Test
    fun peopleGetInserted() {
        val people = listOf(
            personJpaRepository.save(
                PersonEntity(
                    name = "John",
                    groupId = 1,
                    gender = null,
                    dative = "John",
                    passwordHash = "",
                    username = ""
                )
            ),
            personJpaRepository.save(
                PersonEntity(
                    name = "Mary",
                    groupId = 1,
                    gender = null,
                    dative = "Mary",
                    passwordHash = "",
                    username = ""
                )
            ),
            personJpaRepository.save(
                PersonEntity(
                    name = "Josh",
                    groupId = 1,
                    gender = null,
                    dative = "Josh",
                    passwordHash = "",
                    username = ""
                )
            ),
        )
        assert(personJpaRepository.findAll().size == 3)
    }

    @Test
    fun groupBalanceWorksOnEmptyDb() {
        val people = listOf(
            personJpaRepository.save(
                PersonEntity(
                    name = "John",
                    groupId = 1,
                    gender = null,
                    dative = "John",
                    passwordHash = "",
                    username = ""
                )
            ),
            personJpaRepository.save(
                PersonEntity(
                    name = "Mary",
                    groupId = 1,
                    gender = null,
                    dative = "Mary",
                    passwordHash = "",
                    username = ""
                )
            ),
            personJpaRepository.save(
                PersonEntity(
                    name = "Josh",
                    groupId = 1,
                    gender = null,
                    dative = "Josh",
                    passwordHash = "",
                    username = ""
                )
            ),
        )
        debtJpaRepository.save(DebtOperationEntity(
            person1=people[0],
            person2=people[1],
            amount=1000L,
            reason="",
            createdAt=0,
            operationType="debt",
            transactionId=1,
            groupId=1,
        ))
        val res = debtJpaRepository.findGroupBalance(1)[0]
        assert(
            res.getPerson1() == people[0].id &&
            res.getPerson2() == people[1].id &&
            res.getAmount() == 1000L
        )
    }

    @Test
    fun testFullHistory() {
        val people = listOf(
            personJpaRepository.save(
                PersonEntity(
                    name = "John",
                    groupId = 1,
                    gender = null,
                    dative = "John",
                    passwordHash = "",
                    username = ""
                )
            ),
            personJpaRepository.save(
                PersonEntity(
                    name = "Mary",
                    groupId = 1,
                    gender = null,
                    dative = "Mary",
                    passwordHash = "",
                    username = ""
                )
            ),
            personJpaRepository.save(
                PersonEntity(
                    name = "Josh",
                    groupId = 1,
                    gender = null,
                    dative = "Josh",
                    passwordHash = "",
                    username = ""
                )
            ),
        )
        val now = Instant.now()
        debtJpaRepository.save(
            DebtOperationEntity(
                person1 = people[0],
                person2 = people[1],
                amount = 1000L,
                reason = "",
                createdAt = now.toEpochMilli(),
                operationType = "debt",
                transactionId = 1,
                groupId = 1,
            )
        )
        debtJpaRepository.save(
            DebtOperationEntity(
                person1=people[0],
                person2=people[1],
                amount=1000L,
                reason="",
                createdAt= now.toEpochMilli()+1,
                operationType="debt",
                transactionId=1,
                groupId=1,
            ))
        val all =
            debtJpaRepository.findAll().map(DebtOperationEntity::createdAt)
        val after = debtJpaRepository.findByGroupIdAndCreatedAtGreaterThanEqual(
            1,
            now.toEpochMilli()
        ).map(DebtOperationEntity::createdAt)
        assert(all == after)
    }
}
