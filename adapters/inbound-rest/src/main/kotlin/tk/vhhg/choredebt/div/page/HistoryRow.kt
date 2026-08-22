package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.model.DebtOperation
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import tk.vhhg.choredebt.div.DefaultColors.PRIMARY
import tk.vhhg.choredebt.div.DefaultColors.SECONDARY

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
        margins = edgeInsets(all=16),
        background = listOf(
            solidBackground().evaluate(
                color = expression("@{secondary !: $SECONDARY}")
            )
        ),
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
                    text = absoluteTime(op.createdAt),
                    fontSize = 20,
                    textColor = color("#FF888888"),
                )
            )
        },
    )
}

internal fun absoluteTime(createdAt: Instant): String =
    ABSOLUTE_TIME_FORMATTER.format(createdAt)

private val ABSOLUTE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
        .withZone(ZoneOffset.UTC)
