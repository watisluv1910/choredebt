package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.scope.DivScope

fun DivScope.sectionHeader(
    text: String,
    fontSize: Int = 36,
    fontWeight: FontWeight = bold,
    topPadding: Int = 32,
    bottomPadding: Int = 16,
) = this.text(
    text = text,
    fontSize = fontSize,
    fontWeight = fontWeight,
    alignmentHorizontal = center,
    width = matchParentSize(),
    paddings = edgeInsets(top = topPadding, bottom = bottomPadding)
)