package tk.vhhg.choredebt.service.debt

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.forLog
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
     * Each share is `amount / n` cents, plus one extra cent when the division has a remainder.
     * [Transaction.totalAmount] is then set to the original `amount`.
     *
     * @param personId person creating the debt.
     * @param obligors members who share the obligation.
     * @param amount   total amount in cents to split.
     * @param reason   free-text reason stored on every operation.
     *
     * @return created transaction, or `null` if [EachOweService] rolled back.
     */
    @Transactional
    operator fun invoke(
        personId: PersonId,
        obligors: List<PersonId>,
        amount: Long,
        reason: String
    ): Transaction? {
        val splitAmount = amount / obligors.size +
                if (amount % obligors.size == 0L) 0L else 1L

        log.debug(AppMarkers.DEBT) {
            "split person=${personId.value} obligors=${obligors.size} amount=$amount share=$splitAmount reason=${reason.forLog()}"
        }

        val tx = eachOwe(
            personId,
            obligors,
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
