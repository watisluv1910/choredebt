/**
 * Numeric keyboard input template `number-field-template` (white rounded field).
 */
package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.reference
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.divColor

private val numberTextVariableRef = reference<String>("number-text-variable")
private val numberHintRef = reference<String>("number-hint-ref")

private val numberFieldTemplate = template("number-field-template") {
    input(
        background = listOf(solidBackground(color=divColor("#FFFFFF"))),
        fontSize = 32,
        border = border(
            cornerRadius = 16
        ),
        alignmentHorizontal = center,
        width = matchParentSize(),
        textAlignmentHorizontal = center,
        paddings = edgeInsets(
            top = 10,
            bottom = 10,
            left = 10,
            right = 10
        ),
        keyboardType = number
    ) + inputRefs(
        textVariable = numberTextVariableRef,
        hintText = numberHintRef,
    )
}

@Suppress("unused")
fun DivScope.numberField(textVariable: String, hint: String) = render(
    numberFieldTemplate,
    numberTextVariableRef bind textVariable,
    numberHintRef bind hint,
)