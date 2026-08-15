package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.model.DebtOperation
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

/**
 * One history list row for a single [DebtOperation].
 *
 * Derives lender/obligor from person1/person2 + sign(amount) (§6.1):
 * - amount > 0 → person2 owes person1
 * - else → person1 owes person2
 */
internal fun DivScope.HistoryRow(op: DebtOperation): Div {
    val lender: String
    val obligor: String
    if (op.amount > 0) {
        lender = op.person1.name
        obligor = op.person2.name
    } else {
        lender = op.person2.name
        obligor = op.person1.name
    }
    val cancelled = op.cancelled != null
    val primaryColor = if (cancelled) color("#FF888888") else color("#FF000000")
    val strikeStyle = if (cancelled) single else null

    return container(
        id = "historyRow_${op.id}",
        orientation = vertical,
        width = matchParentSize(),
        paddings = edgeInsets(all = 12),
        background = listOf(solidBackground(color = color("#0E000000"))),
        border = border(cornerRadius = 12),
        items = buildList {
            if (cancelled) {
                add(
                    text(
                        text = "Cancelled",
                        fontSize = 20,
                        fontWeight = bold,
                        textColor = color("#FFCC0000"),
                    )
                )
            }
            add(
                text(
                    text = "$obligor owes $lender",
                    fontSize = 28,
                    fontWeight = bold,
                    textColor = primaryColor,
                    strike = strikeStyle,
                )
            )
            add(
                text(
                    text = abs(op.amount).toString(),
                    fontSize = 24,
                    textColor = primaryColor,
                    strike = strikeStyle,
                )
            )
            add(
                text(
                    text = op.reason,
                    fontSize = 24,
                    textColor = primaryColor,
                )
            )
            add(
                text(
                    text = relativeTime(op.createdAt),
                    fontSize = 20,
                    textColor = color("#FF888888"),
                )
            )
        },
    )
}

internal fun relativeTime(createdAt: Instant, now: Instant = Instant.now()): String {
    val seconds = Duration.between(createdAt, now).seconds.coerceAtLeast(0)
    return when {
        seconds < 60 -> "just now"
        seconds < 3600 -> "${seconds / 60}m ago"
        seconds < 86400 -> "${seconds / 3600}h ago"
        seconds < 86400 * 30 -> "${seconds / 86400}d ago"
        else -> createdAt.toString()
    }
}
