/**
 * Full-width rounded button template `wide-button` (secondary fill, centered 24sp text).
 */
package tk.vhhg.choredebt.div.template

import divkit.dsl.scope.DivScope
import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.expression
import divkit.dsl.core.reference
import tk.vhhg.choredebt.div.DefaultColors
import tk.vhhg.choredebt.div.onSecondaryTextColor

private val actionRef  = reference<List<Action>>("action-ref")
private val textRef  = reference<String>("text-ref")


private val wideButtonTemplate = template("wide-button") {
    text(
        width = matchParentSize(),
        fontSize = 24,
        background = listOf(
            solidBackground().evaluate(
                color = expression("@{secondary !: ${DefaultColors.SECONDARY}}")
            )
        ),
        border = border(cornerRadius = 16),
        paddings = edgeInsets(all=8),
        textAlignmentHorizontal = center,
        alignmentVertical = center,
    ).evaluate(
        textColor = onSecondaryTextColor(),
    ).defer(
        actions = actionRef,
        text = textRef
    )
}


fun DivScope.wideButton(text: String, action: Action) = render(
    wideButtonTemplate,
    textRef bind text,
    actionRef bind action.asList(),
)

fun DivScope.wideButton(text: String, actions: List<Action>) = render(
    wideButtonTemplate,
    textRef bind text,
    actionRef bind actions,
)