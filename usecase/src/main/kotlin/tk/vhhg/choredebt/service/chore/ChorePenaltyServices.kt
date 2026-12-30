package tk.vhhg.choredebt.service.chore

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.log.forLog
import tk.vhhg.choredebt.model.ChoreRules
import tk.vhhg.choredebt.model.DebtRules
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.port.AlwaysClaimChorePenaltyLedger
import tk.vhhg.choredebt.port.ChoreEventRepository
import tk.vhhg.choredebt.port.ChorePenaltyLedger
import tk.vhhg.choredebt.port.ChoreRepository
import tk.vhhg.choredebt.port.DebtRepository
import tk.vhhg.choredebt.port.GroupChoreSettingsRepository
import tk.vhhg.choredebt.port.GroupDebtsChangedPort
import tk.vhhg.choredebt.port.NoOpGroupDebtsChangedPort
import tk.vhhg.choredebt.port.NoOpPushDeliveryPort
import tk.vhhg.choredebt.port.PersonRepository
import tk.vhhg.choredebt.port.PushDeliveryPort
import tk.vhhg.choredebt.service.PushFormatter
import tk.vhhg.choredebt.service.notifyGroupDebtsChanged
import tk.vhhg.choredebt.service.pushAfterCommit
import java.time.Clock
import java.time.Instant

/**
 * Application service that increments missed-day counters on overdue open assignments.
 */
@Service
class IncrementMissedDaysService(
    private val choreRepository: ChoreRepository,
    private val eventRepository: ChoreEventRepository,
    private val settingsRepository: GroupChoreSettingsRepository,
    private val clock: Clock,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Add one missed day to the assignee's responsibility row when the open event is overdue.
     *
     * Uses the group timezone for `today` and [ChoreRules.shouldIncrementMissed] so a row
     * is incremented at most once per local date.
     *
     * @param groupId group whose open events are scanned.
     *
     * @return number of responsibility rows updated.
     */
    @Transactional
    operator fun invoke(groupId: GroupId): Int {
        val zone = settingsRepository.getOrCreate(groupId).zoneId
        val now = clock.instant()
        val today = now.atZone(zone).toLocalDate()
        var updated = 0
        for (event in eventRepository.listOpen(groupId)) {
            val chore = choreRepository.find(event.choreId) ?: continue
            if (chore.archived) continue
            val overdue = ChoreRules.isOverdue(event.assignedAt, now, chore.overdueAfterDays)
            val row = choreRepository.lockResponsibility(chore.id, event.assignedPersonId) ?: continue
            if (!ChoreRules.shouldIncrementMissed(row.lastIncrementDate, today, overdue)) continue
            choreRepository.saveResponsibility(
                row.copy(daysMissed = row.daysMissed + 1, lastIncrementDate = today)
            )
            updated++
        }
        log.debug(AppMarkers.JOB) { "missed days group=${groupId.value} updated=$updated" }
        return updated
    }
}

/**
 * Application service that records a chore-typed debt from a punished person to one counterpart.
 *
 * Amounts are cents. A zero amount is ignored. Live-update listeners are notified only after
 * a successful commit.
 *
 */
@Service
class PunishmentService(
    private val debtRepository: DebtRepository,
    private val personRepository: PersonRepository,
    private val liveUpdates: GroupDebtsChangedPort = NoOpGroupDebtsChangedPort,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Record that `punishedOne` owes `amount` cents to `other`.
     *
     * Stores one [tk.vhhg.choredebt.model.DebtOperation] of type
     * [tk.vhhg.choredebt.model.OperationType.CHORE] under a new transaction id.
     * Both people must belong to the same group.
     *
     * @param punishedOne person who owes the fine.
     * @param other       counterpart who is owed.
     * @param amount      signed amount in cents; `0` is a no-op.
     * @param reason      free-text reason, cut to [DebtRules.MAX_REASON_LENGTH] characters.
     *
     * @return the created operation, or `null` if the amount is zero, a person is missing, or they are in different groups.
     */
    @Transactional
    operator fun invoke(
        punishedOne: PersonId,
        other: PersonId,
        amount: Long,
        reason: String
    ): tk.vhhg.choredebt.model.DebtOperation? {
        if (amount == 0L) return null
        val punished = personRepository[punishedOne] ?: return null
        val counterpart = personRepository[other] ?: return null
        if (punished.groupId != counterpart.groupId) return null
        val groupId = punished.groupId
        val person1: PersonId
        val person2: PersonId
        val fixedAmount: Long
        if (other < punishedOne) {
            person1 = other
            person2 = punishedOne
            fixedAmount = amount
        } else {
            person1 = punishedOne
            person2 = other
            fixedAmount = -amount
        }
        val op = debtRepository.addDebt(
            personId = person1,
            obligorId = person2,
            amount = fixedAmount,
            reason = reason.take(DebtRules.MAX_REASON_LENGTH),
            type = tk.vhhg.choredebt.model.OperationType.CHORE,
            txId = debtRepository.getNextTransactionId(groupId),
            groupId = groupId,
            createdAt = Instant.now(),
        ) ?: return null
        notifyGroupDebtsChanged(liveUpdates, groupId)
        log.info(AppMarkers.DEBT) {
            "punishment stored punished=${punishedOne.value} other=${other.value} amount=$amount reason=${reason.forLog()} tx=${op.transactionId}"
        }
        return op
    }
}

/**
 * Application service that applies automatic overdue fines for open chore assignments.
 *
 * Automatic fines apply only when both the group [penaltyEnabled][tk.vhhg.choredebt.model.GroupChoreSettings.penaltyEnabled]
 * flag and the chore flags [punishable][tk.vhhg.choredebt.model.Chore.punishable] and
 * [penaltyEnabled][tk.vhhg.choredebt.model.Chore.penaltyEnabled] allow them. Amounts are cents
 * ([penaltyAmountCents][tk.vhhg.choredebt.model.Chore.penaltyAmountCents]).
 *
 */
@Service
class EvaluateChorePenaltiesService(
    private val choreRepository: ChoreRepository,
    private val eventRepository: ChoreEventRepository,
    private val settingsRepository: GroupChoreSettingsRepository,
    private val personRepository: PersonRepository,
    private val punishmentService: PunishmentService,
    private val clock: Clock,
    private val push: PushDeliveryPort = NoOpPushDeliveryPort,
    private val ledger: ChorePenaltyLedger = AlwaysClaimChorePenaltyLedger,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Fine the assignee of each overdue open event toward every other group member.
     *
     * Returns immediately when the group penalty flag is off. Each successful
     * [PunishmentService] call counts as one created fine. The assignee is told
     * on their devices.
     *
     * @param groupId group whose open events are evaluated.
     *
     * @return number of chore-typed debt operations created.
     */
    @Transactional
    operator fun invoke(groupId: GroupId): Int {
        val settings = settingsRepository.getOrCreate(groupId)
        if (!settings.penaltyEnabled) {
            log.debug(AppMarkers.JOB) { "penalties skipped group=${groupId.value} flag off" }
            return 0
        }
        val now = clock.instant()
        val today = now.atZone(settings.zoneId).toLocalDate()
        val members = personRepository.getPeopleInGroup(groupId)
        var created = 0
        for (event in eventRepository.listOpen(groupId)) {
            val chore = choreRepository.find(event.choreId) ?: continue
            if (chore.archived || !chore.punishable || !chore.penaltyEnabled) continue
            if (!ChoreRules.isOverdue(event.assignedAt, now, chore.overdueAfterDays)) continue
            if (!ledger.tryClaim(event.id, today)) continue
            val before = created
            for (other in members) {
                if (other.id == event.assignedPersonId) continue
                if (punishmentService(
                        event.assignedPersonId,
                        other.id,
                        chore.penaltyAmountCents,
                        chore.name,
                    ) != null
                ) {
                    created++
                }
            }
            if (created > before) {
                pushAfterCommit(
                    push,
                    listOf(event.assignedPersonId),
                    PushFormatter.fine(chore.name, chore.id.value, chore.penaltyAmountCents),
                )
            }
        }
        log.info(AppMarkers.JOB) { "penalties evaluated group=${groupId.value} created=$created" }
        return created
    }
}
