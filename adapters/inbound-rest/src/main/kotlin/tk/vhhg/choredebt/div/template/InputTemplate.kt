/**
 * Generic white rounded input template `input-field` (id, hint, keyboard, font size).
 */
package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.reference
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.divColor

private val textVariableRef = reference<String>("number-text-variable")
private val hintRef = reference<String>("number-hint-ref")

private val keyboardTypeRef = reference<Input.KeyboardType>("kbd-type")

private val idRef = reference<String>("id-ref")

private val fontSizeRef = reference<Int>("font-size")

private val inputTemplate = template("input-field") {
    input(
        background = listOf(solidBackground(color=divColor("#FFFFFF"))),
        border = border(cornerRadius = 16),
        alignmentHorizontal = center,
        width = matchParentSize(),
        textAlignmentHorizontal = center,
        paddings = edgeInsets(
            top = 10,
            bottom = 10,
            left = 10,
            right = 10
        ),
    ) + inputRefs(
        fontSize = fontSizeRef,
        id = idRef,
        textVariable = textVariableRef,
        hintText = hintRef,
        keyboardType = keyboardTypeRef,
    )
}

fun DivScope.inputField(
    id: String,
    textVariable: String,
    hint: String,
    keyboardType: Input.KeyboardType = single_line_text,
    fontSize: Int = 32
) = render(
    inputTemplate,
    idRef bind id,
    textVariableRef bind textVariable,
    hintRef bind hint,
    keyboardTypeRef bind keyboardType,
    fontSizeRef bind fontSize
)