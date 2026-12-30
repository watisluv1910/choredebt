package tk.vhhg.choredebt.service.debt

import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.MoneyRules
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person

/**
 * Format Russian who-owes-whom sentences.
 *
 * The browser, DivKit, Telegram, and push messages share this wording. Adapters
 * with their own markup pass `text` and `money` to escape names and decorate
 * amounts.
 */
object DebtFormatter {
    /**
     * Format a pairwise net.
     *
     * @param balance pairwise net in cents.
     * @param text    applied to every name.
     * @param money   applied to the amount in cents.
     *
     * @return sentence such as `Боб должен Алисе 10,00`, or an empty string for a settled pair.
     */
    fun balanceLine(
        balance: Balance,
        text: (String) -> String = { it },
        money: (Long) -> String = MoneyRules::format,
    ): String {
        if (balance.amount == 0L) return ""

        val debtor: Person
        val creditor: Person
        if (balance.amount > 0L) {
            debtor = balance.person2
            creditor = balance.person1
        } else {
            debtor = balance.person1
            creditor = balance.person2
        }

        val owes = if (debtor.gender == Gender.FEMALE) "должна" else "должен"
        return "${text(debtor.name)} $owes ${text(creditor.dative)} ${money(balance.amount)}"
    }

    /**
     * Format one history operation: who owed, returned, or paid into the shared fund.
     *
     * @param op    one operation inside a history transaction.
     * @param text  applied to every name.
     * @param money applied to the amount in cents.
     *
     * @return sentence such as `Алиса вернула Бобу 5,00`.
     */
    fun operationLine(
        op: DebtOperation,
        text: (String) -> String = { it },
        money: (Long) -> String = MoneyRules::format,
    ): String {
        val subject: Person
        val counterpart: Person
        if (isPerson1First(op)) {
            counterpart = op.person1
            subject = op.person2
        } else {
            subject = op.person1
            counterpart = op.person2
        }

        val female = subject.gender == Gender.FEMALE
        val verb = when (op.operationType) {
            OperationType.CHORE -> if (female) "внесла в общий фонд" else "внёс в общий фонд"
            OperationType.DEBT -> if (female) "должна" else "должен"
            OperationType.RETURN -> if (female) "вернула" else "вернул"
        }

        return if (op.operationType == OperationType.CHORE) {
            "${text(subject.name)} $verb ${money(op.amount)}"
        } else {
            "${text(subject.name)} $verb ${text(counterpart.dative)} ${money(op.amount)}"
        }
    }

    /**
     * Choose display order: person1 first for positive chore/debt amounts,
     * or for negative return amounts.
     */
    private fun isPerson1First(op: DebtOperation): Boolean =
        op.amount > 0L && op.operationType in listOf(
            OperationType.CHORE,
            OperationType.DEBT,
        ) || op.amount < 0L && op.operationType == OperationType.RETURN
}
