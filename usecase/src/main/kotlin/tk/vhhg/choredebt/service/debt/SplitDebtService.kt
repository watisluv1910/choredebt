package tk.vhhg.choredebt.service.debt

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.forLog
import tk.vhhg.choredebt.model.DebtRules
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.Transaction

/**
 * Application service that splits a total amount across counterparts with ceiling division,
 * then records the per-person obligations through [EachOweService].
 */
@Service
class SplitDebtService(private val eachOwe: EachOweService) {

    private val log = KotlinLogging.logger {}

    /**
     * Split `amount` across `obligors` and record the resulting debts.
     *
     * Each share comes from [DebtRules.share]; a repeated id counts once.
     * [Transaction.totalAmount] is then set to the original `amount`.
     *
     * @param personId person creating the debt.
     * @param obligors members who share the obligation.
     * @param amount   total amount in cents to split.
     * @param reason   free-text reason stored on every operation.
     *
     * @return created transaction, or `null` if `obligors` is empty or [EachOweService] rejected it.
     */
    @Transactional
    operator fun invoke(
        personId: PersonId,
        obligors: List<PersonId>,
        amount: Long,
        reason: String
    ): Transaction? {
        val participants = obligors.distinct()
        if (participants.isEmpty()) {
            log.warn(AppMarkers.DEBT) { "split without obligors person=${personId.value}" }
            return null
        }
        val splitAmount = DebtRules.share(amount, participants.size)

        log.debug(AppMarkers.DEBT) {
            "split person=${personId.value} obligors=${participants.size} amount=$amount share=$splitAmount reason=${reason.forLog()}"
        }

        val tx = eachOwe(
            personId,
            participants,
            splitAmount,
            reason
        )?.copy(totalAmount = amount)

        if (tx == null) {
            log.warn(AppMarkers.DEBT) { "split failed person=${personId.value} amount=$amount" }
        } else {
            log.info(AppMarkers.DEBT) {
                "split stored person=${personId.value} ops=${tx.body.size} amount=$amount"
            }
        }

        return tx
    }

}
