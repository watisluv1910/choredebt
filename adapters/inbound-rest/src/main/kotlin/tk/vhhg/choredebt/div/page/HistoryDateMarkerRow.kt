package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.onPrimaryTextColor

/**
 * Visual-only calendar-day separator between history transaction cards.
 *
 * Plain centered label — no card chrome, no black rule.
 *
 * @param label text from `formatHistoryDateMarker` (Russian `d MMMM yyyy`)
 *
 * @return DivKit text node
 */
internal fun DivScope.HistoryDateMarkerRow(label: String): Div = text(
    text = label,
    fontSize = 20,
    textAlignmentHorizontal = center,
    width = matchParentSize(),
    margins = edgeInsets(left = 16, right = 16, top = 8, bottom = 8),
).evaluate(
    textColor = onPrimaryTextColor()
)
