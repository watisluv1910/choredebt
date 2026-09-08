/**
 * Centered wrap-content text input template `text-field-with-hint`.
 */
package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.reference
import divkit.dsl.scope.DivScope

private val textVariableRef = reference<String>("text-variable")
private val hintRef = reference<String>("hint-ref")

private val textFieldWithHintTemplate = template("text-field-with-hint") {
    input(
        fontSize = 32,
        alignmentHorizontal = center,
        width = wrapContentSize(),
        textAlignmentHorizontal = center,
        paddings = edgeInsets(
            top = 10,
            bottom = 10,
            left = 10,
            right = 10
        )
    ) + inputRefs(
        textVariable = textVariableRef,
        hintText = hintRef,
    )
}

fun DivScope.textFieldWithHint(textVariable: String, hint: String) = render(
    textFieldWithHintTemplate,
    textVariableRef bind textVariable,
    hintRef bind hint,
)