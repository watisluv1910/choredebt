package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.reference
import divkit.dsl.scope.DivScope

private val numberTextVariableRef = reference<String>("number-text-variable")
private val numberHintRef = reference<String>("number-hint-ref")

private val numberFieldTemplate = template("number-field-template") {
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
        ),
        keyboardType = number
    ) + inputRefs(
        textVariable = numberTextVariableRef,
        hintText = numberHintRef,
    )
}

fun DivScope.numberField(textVariable: String, hint: String) = render(
    numberFieldTemplate,
    numberTextVariableRef bind textVariable,
    numberHintRef bind hint,
)