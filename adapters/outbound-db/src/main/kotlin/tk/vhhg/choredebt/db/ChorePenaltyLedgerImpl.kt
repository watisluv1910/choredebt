package tk.vhhg.choredebt.db

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.port.ChorePenaltyLedger
import java.time.LocalDate

/**
 * Inserts `(event_id, local_date)` into `chore_penalty_ledger`.
 *
 * A unique primary key makes a second claim a no-op.
 */
@Repository
class ChorePenaltyLedgerImpl(
    private val jdbcTemplate: JdbcTemplate,
) : ChorePenaltyLedger {

    override fun tryClaim(eventId: ChoreEventId, localDate: LocalDate): Boolean {
        val inserted = jdbcTemplate.update(
            "insert into chore_penalty_ledger (event_id, local_date) values (?, ?) on conflict do nothing",
            eventId.value,
            java.sql.Date.valueOf(localDate),
        )

        return inserted == 1
    }
}
