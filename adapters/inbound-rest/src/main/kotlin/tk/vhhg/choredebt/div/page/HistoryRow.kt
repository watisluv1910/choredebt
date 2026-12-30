package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.DefaultColors.SECONDARY
import tk.vhhg.choredebt.div.onSecondaryTextColor
import tk.vhhg.choredebt.model.HistoryTransaction
import java.time.ZoneOffset

/**
 * One history list row for a single [tk.vhhg.choredebt.model.HistoryTransaction].
 *
 * Layout (top → bottom): centered reason, 2px black separator, left-aligned operation lines
 * (`должен` / `вернул`), left-aligned shared timestamp. No cancellation UI.
 *
 * `withExplicitOffset` adds a GMT±N suffix (used for the SSE/disk-cached latest row).
 *
 * @param tx transaction to render
 * @param zone offset for the timestamp
 * @param withExplicitOffset `true` to append `GMT±N`
 *
 * @return DivKit tree (`id` `historyRow_<transactionId>`)
 */
internal fun DivScope.HistoryRow(
    tx: HistoryTransaction,
    zone: ZoneOffset = ZoneOffset.UTC,
    withExplicitOffset: Boolean = false,
): Div = container(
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
                    text = tx.reason.asDivText(),
                    fontSize = 24,
                    textAlignmentHorizontal = center,
                    width = matchParentSize(),
                ).evaluate(
                    textColor = onSecondaryTextColor(),
                )
            )
            add(
                column(
                    height = fixedSize(2),
                    width = matchParentSize(),
                    background = listOf(
                        solidBackground().evaluate(
                            color = onSecondaryTextColor(),
                        )
                    ),
                )
            )
        }
        for (op in tx.operations) {
            add(
                text(
                    text = formatOperation(op),
                    fontSize = 28,
                    width = matchParentSize(),
                ).evaluate(
                    textColor = onSecondaryTextColor(),
                )
            )
        }
        add(
            text(
                margins = edgeInsets(top = 16),
                text = if (withExplicitOffset) {
                    formatCachedHistoryTimestamp(tx.createdAt, zone)
                } else {
                    formatHistoryTimestamp(tx.createdAt, zone)
                },
                fontSize = 20,
                width = matchParentSize(),
                alpha = 0.5,
            ).evaluate(
                textColor = onSecondaryTextColor(),
            )
        )
    },
)
