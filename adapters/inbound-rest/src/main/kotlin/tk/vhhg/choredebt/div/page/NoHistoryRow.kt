package tk.vhhg.choredebt.div.page

import divkit.dsl.scope.DivScope
import divkit.dsl.*
import divkit.dsl.core.expression
import tk.vhhg.choredebt.div.DefaultColors
import tk.vhhg.choredebt.div.Res
import tk.vhhg.choredebt.div.onSecondaryTextColor

fun DivScope.NoHistoryRow() = text(
    text = Res.no_operations_created_yet.ru,
    background = listOf(
        solidBackground().evaluate(
            color = expression("@{secondary !: ${DefaultColors.SECONDARY}}")
        )
    ),
    textAlignmentHorizontal = center,
    textAlignmentVertical = center,
    width = matchParentSize(),
    paddings = edgeInsets(all = 12),
    margins = edgeInsets(all=16),
    border = border(cornerRadius = 16)
).evaluate(
    textColor = onSecondaryTextColor(),
)