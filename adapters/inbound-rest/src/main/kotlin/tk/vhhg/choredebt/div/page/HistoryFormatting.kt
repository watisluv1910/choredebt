/**
 * History list copy: operation sentences, timestamps, GMT labels, and date-marker interleaving
 * for `GET /div/history` and SSE latest-row JSON.
 */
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
 * Same party/verb logic as Telegram `MessageFormatter.formatOperation`, without markdown
 * escaping or a trailing reason (the card already shows [tk.vhhg.choredebt.model.HistoryTransaction.reason]).
 *
 * @param op one operation inside a history transaction
 *
 * @return Russian sentence such as `Alice должен Bob 1,00`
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

/**
 * Formats `createdAt` as `dd.MM.yyyy HH:mm` in `zone`.
 *
 * @param createdAt instant stored on the transaction
 * @param zone `X-Timezone` offset
 *
 * @return timestamp without a GMT suffix
 */
internal fun formatHistoryTimestamp(createdAt: Instant, zone: ZoneOffset = ZoneOffset.UTC): String =
    HISTORY_TIMESTAMP_FORMATTER.withZone(zone).format(createdAt)

/**
 * Same as [formatHistoryTimestamp] plus an explicit GMT offset, e.g. `01.05.2024 17:30 GMT+3`.
 *
 * Zero offset minutes are omitted (`GMT+3`); non-zero minutes keep `GMT+3:30`.
 *
 * @param createdAt instant stored on the transaction
 * @param zone `X-Timezone` offset
 *
 * @return timestamp with GMT suffix (used for SSE / cached latest row)
 */
internal fun formatCachedHistoryTimestamp(createdAt: Instant, zone: ZoneOffset = ZoneOffset.UTC): String =
    "${formatHistoryTimestamp(createdAt, zone)} ${formatGmtOffsetLabel(zone)}"

/**
 * Renders `zone` as `GMT+0`, `GMT+3`, or `GMT+3:30`.
 *
 * @param zone offset
 *
 * @return label appended by [formatCachedHistoryTimestamp]
 */
internal fun formatGmtOffsetLabel(zone: ZoneOffset): String {
    if (zone.totalSeconds == 0) return "GMT+0"
    val totalMinutes = zone.totalSeconds / 60
    val sign = if (totalMinutes >= 0) "+" else "-"
    val absMinutes = totalMinutes.absoluteValue
    val hours = absMinutes / 60
    val minutes = absMinutes % 60
    return if (minutes == 0) "GMT$sign$hours" else "GMT$sign$hours:${"%02d".format(minutes)}"
}

/**
 * Russian calendar label `d MMMM yyyy` for a date-marker row.
 *
 * @param day local date in the viewer's zone
 *
 * @return marker text
 */
internal fun formatHistoryDateMarker(day: LocalDate): String =
    HISTORY_DATE_MARKER_FORMATTER.format(day)

/**
 * Calendar day of `createdAt` in `zone`.
 *
 * @param createdAt transaction instant
 * @param zone `X-Timezone` offset
 *
 * @return local date used to group history rows
 */
internal fun localDate(createdAt: Instant, zone: ZoneOffset = ZoneOffset.UTC): LocalDate =
    createdAt.atZone(zone).toLocalDate()

/**
 * Interleaves date-marker entries around transactions ordered newest → oldest.
 *
 * - `reverse` `false` (default): marker **before** the first tx of each day
 *   (normal top-down list).
 * - `reverse` `true`: marker **after** the last tx of each day (chat /
 *   `LazyColumn(reverseLayout)` — index 0 at the bottom, so the marker renders above that
 *   day's cards).
 *
 * `previousDay` is the calendar day of the cursor transaction (prior page) in `zone`:
 *
 * - normal: suppresses a duplicate leading marker when the page continues the same day;
 * - reverse: if this page starts on a different day, emits `previousDay`'s marker first
 *   (day closed between pages). Trailing day on a page with `hasMore` stays open until a
 *   later page.
 *
 * @param transactions page items, newest first
 * @param previousDay calendar day of the cursor transaction, or `null` on the first page
 * @param reverse date-marker placement
 * @param hasMore whether `nextCursor` is non-null
 * @param zone `X-Timezone` offset
 *
 * @return mixed marker and transaction entries
 */
internal fun interleaveHistoryDateMarkers(
    transactions: List<HistoryTransaction>,
    previousDay: LocalDate?,
    reverse: Boolean = false,
    hasMore: Boolean = false,
    zone: ZoneOffset = ZoneOffset.UTC,
): List<HistoryListEntry> {
    fun dayOf(instant: Instant) = localDate(instant, zone)
    if (reverse) {
        return buildList {
            if (previousDay != null && transactions.isNotEmpty()) {
                val firstDay = dayOf(transactions.first().createdAt)
                if (firstDay != previousDay) {
                    add(HistoryListEntry.DateMarker(previousDay))
                }
            }
            for (index in transactions.indices) {
                val tx = transactions[index]
                val day = dayOf(tx.createdAt)
                add(HistoryListEntry.Transaction(tx))
                val nextDay = transactions.getOrNull(index + 1)?.let { dayOf(it.createdAt) }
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
            val day = dayOf(tx.createdAt)
            if (prevDay == null || day != prevDay) {
                add(HistoryListEntry.DateMarker(day))
                prevDay = day
            }
            add(HistoryListEntry.Transaction(tx))
        }
    }
}

/** One flattened history list item: a day label or a transaction. */
internal sealed class HistoryListEntry {
    data class DateMarker(val day: LocalDate) : HistoryListEntry()
    data class Transaction(val tx: HistoryTransaction) : HistoryListEntry()
}

private val HISTORY_TIMESTAMP_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

private val HISTORY_DATE_MARKER_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy")
        .withLocale(Locale.forLanguageTag("ru"))
