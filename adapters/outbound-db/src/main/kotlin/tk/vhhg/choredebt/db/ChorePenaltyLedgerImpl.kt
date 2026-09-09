package tk.vhhg.choredebt.db

import jakarta.persistence.EntityManager
import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.port.ChorePenaltyLedger
import java.time.LocalDate

/**
 * Inserts `(event_id, local_date)` into `chore_penalty_ledger`.
 *
 * A unique primary key makes a second claim a no-op. Runs on the JPA
 * connection so a claim in the same transaction as the event insert can
 * see the event row.
 */
@Repository
class ChorePenaltyLedgerImpl(
    private val entityManager: EntityManager,
) : ChorePenaltyLedger {

    override fun tryClaim(eventId: ChoreEventId, localDate: LocalDate): Boolean {
        entityManager.flush()

        val inserted = entityManager.createNativeQuery(
            "INSERT INTO chore_penalty_ledger (event_id, local_date) VALUES (?1, ?2) ON CONFLICT DO NOTHING",
        ).setParameter(1, eventId.value).setParameter(2, localDate).executeUpdate()

        return inserted == 1
    }
}
