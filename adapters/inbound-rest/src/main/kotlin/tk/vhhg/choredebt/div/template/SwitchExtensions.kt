/**
 * Horizontal label-switch-label control used on the legacy `RegisterPage`.
 */
package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.onPrimaryTextColor

fun DivScope.labeledSwitch(
    leftText: String,
    rightText: String,
    switchVariable: String,
    fontSize: Int = 32,
    switchWidth: Int = 80,
    switchHeight: Int = 48,
) = row(
    width = matchParentSize(),
    alignmentHorizontal = center,
    itemSpacing = 16,
    items = listOf(
        text(
            text = leftText,
            fontSize = fontSize,
            alignmentHorizontal = end,
            width = wrapContentSize(),
            textAlignmentHorizontal = center
        ).evaluate(
            textColor = onPrimaryTextColor(),
        ),
        switch(
            isOnVariable = switchVariable,
            width = fixedSize(switchWidth),
            height = fixedSize(switchHeight),
            alignmentHorizontal = center
        ),
        text(
            text = rightText,
            fontSize = fontSize,
            alignmentHorizontal = start,
            width = wrapContentSize(),
            textAlignmentHorizontal = center
        ).evaluate(
            textColor = onPrimaryTextColor(),
        )
    )
)
