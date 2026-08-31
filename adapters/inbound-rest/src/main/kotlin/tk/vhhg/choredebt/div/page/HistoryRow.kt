package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.DefaultColors.SECONDARY
import tk.vhhg.choredebt.model.HistoryTransaction

/**
 * One history list row for a single [HistoryTransaction].
 *
 * Layout (top → bottom): centered reason, 2px black separator, left-aligned operation lines
 * (`должен` / `вернул`), left-aligned shared timestamp. No cancellation UI.
 */
internal fun DivScope.HistoryRow(tx: HistoryTransaction): Div = container(
    id = "historyRow_${tx.transactionId}",
    orientation = vertical,
    width = matchParentSize(),
    paddings = edgeInsets(all = 12),
    margins = edgeInsets(all = 16),
    background = listOf(
        solidBackground().evaluate(
            color = expression("@{secondary !: $SECONDARY}")
        )
    ),
    border = border(cornerRadius = 12),
    items = buildList {
        if (tx.reason.isNotEmpty()) {
            add(
                text(
                    text = tx.reason,
                    fontSize = 24,
                    textColor = color("#FF000000"),
                    textAlignmentHorizontal = center,
                    width = matchParentSize(),
                )
            )
            add(
                column(
                    height = fixedSize(2),
                    width = matchParentSize(),
                    background = solidBackground(color = color("#000000")).asList(),
                )
            )
        }
        for (op in tx.operations) {
            add(
                text(
                    text = formatOperation(op),
                    fontSize = 28,
                    textColor = color("#FF000000"),
                    width = matchParentSize(),
                )
            )
        }
        add(
            text(
                text = formatHistoryTimestamp(tx.createdAt),
                fontSize = 20,
                textColor = color("#FF888888"),
                width = matchParentSize(),
            )
        )
    },
)
