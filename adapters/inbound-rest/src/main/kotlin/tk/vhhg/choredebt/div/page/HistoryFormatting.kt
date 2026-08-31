package tk.vhhg.choredebt.div.page

import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.HistoryTransaction
import tk.vhhg.choredebt.model.OperationType
import tk.vhhg.choredebt.model.Person
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.absoluteValue

private const val CENTS_IN_UNIT = 100

/**
 * Same party/verb logic as Telegram [MessageFormatter.formatOperation], without markdown
 * escaping or a trailing reason (the card already shows [HistoryTransaction.reason]).
 */
internal fun formatOperation(op: DebtOperation): String {
    val amount = formatAmount(op.amount)
    val p1: Person
    val p2: Person
    if (isPerson1First(op)) {
        p1 = op.person1
        p2 = op.person2
    } else {
        p2 = op.person1
        p1 = op.person2
    }
    val owes = when {
        p2.gender == Gender.FEMALE && op.operationType == OperationType.CHORE -> "внесла в общий фонд"
        p2.gender == Gender.MALE && op.operationType == OperationType.CHORE -> "внёс в общий фонд"
        p2.gender == Gender.MALE && op.operationType == OperationType.DEBT -> "должен"
        p2.gender == Gender.FEMALE && op.operationType == OperationType.DEBT -> "должна"
        p2.gender == Gender.MALE && op.operationType == OperationType.RETURN -> "вернул"
        p2.gender == Gender.FEMALE && op.operationType == OperationType.RETURN -> "вернула"
        op.operationType == OperationType.RETURN -> "вернул"
        else -> "должен"
    }
    return if (op.operationType == OperationType.CHORE) {
        "${p2.name} $owes $amount"
    } else {
        "${p2.name} $owes ${p1.dative} $amount"
    }
}

private fun formatAmount(amount: Long): String =
    "%d,%02d".format(
        amount.absoluteValue / CENTS_IN_UNIT,
        amount.absoluteValue % CENTS_IN_UNIT,
    )

private fun isPerson1First(op: DebtOperation): Boolean =
    op.amount > 0L && op.operationType in listOf(
        OperationType.CHORE,
        OperationType.DEBT,
    ) || op.amount < 0L && op.operationType == OperationType.RETURN

internal fun formatHistoryTimestamp(createdAt: Instant): String =
    HISTORY_TIMESTAMP_FORMATTER.format(createdAt)

internal fun formatHistoryDateMarker(day: LocalDate): String =
    HISTORY_DATE_MARKER_FORMATTER.format(day)

internal fun utcLocalDate(createdAt: Instant): LocalDate =
    createdAt.atZone(ZoneOffset.UTC).toLocalDate()

/**
 * Interleaves date-marker entries around transactions ordered newest → oldest.
 *
 * - [reverse] `false` (default): marker **before** the first tx of each day (normal top-down list).
 * - [reverse] `true`: marker **after** the last tx of each day (chat / `LazyColumn(reverseLayout)` —
 *   index 0 at the bottom, so the marker renders above that day's cards).
 *
 * [previousDay] is the UTC day of the cursor transaction (prior page):
 * - normal: suppresses a duplicate leading marker when the page continues the same day;
 * - reverse: if this page starts on a different day, emits [previousDay]'s marker first (day closed
 *   between pages). Trailing day on a page with [hasMore] stays open until a later page.
 */
internal fun interleaveHistoryDateMarkers(
    transactions: List<HistoryTransaction>,
    previousDay: LocalDate?,
    reverse: Boolean = false,
    hasMore: Boolean = false,
): List<HistoryListEntry> {
    if (reverse) {
        return buildList {
            if (previousDay != null && transactions.isNotEmpty()) {
                val firstDay = utcLocalDate(transactions.first().createdAt)
                if (firstDay != previousDay) {
                    add(HistoryListEntry.DateMarker(previousDay))
                }
            }
            for (index in transactions.indices) {
                val tx = transactions[index]
                val day = utcLocalDate(tx.createdAt)
                add(HistoryListEntry.Transaction(tx))
                val nextDay = transactions.getOrNull(index + 1)?.let { utcLocalDate(it.createdAt) }
                when {
                    nextDay != null && nextDay != day -> add(HistoryListEntry.DateMarker(day))
                    nextDay == null && !hasMore -> add(HistoryListEntry.DateMarker(day))
                }
            }
        }
    }
    var prevDay = previousDay
    return buildList {
        for (tx in transactions) {
            val day = utcLocalDate(tx.createdAt)
            if (prevDay == null || day != prevDay) {
                add(HistoryListEntry.DateMarker(day))
                prevDay = day
            }
            add(HistoryListEntry.Transaction(tx))
        }
    }
}

internal sealed class HistoryListEntry {
    data class DateMarker(val day: LocalDate) : HistoryListEntry()
    data class Transaction(val tx: HistoryTransaction) : HistoryListEntry()
}

private val HISTORY_TIMESTAMP_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
        .withZone(ZoneOffset.UTC)

private val HISTORY_DATE_MARKER_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy")
        .withLocale(Locale.forLanguageTag("ru"))
