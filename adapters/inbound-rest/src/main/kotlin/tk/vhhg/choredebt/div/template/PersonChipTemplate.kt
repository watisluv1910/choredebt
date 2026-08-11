package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.reference
import divkit.dsl.scope.DivScope

private val chipTextReference = reference<String>("chip-text")
private val chipFontSizeReference = reference<Int>("chip-font-size")
private val chipBackgroundReference = reference<List<Background>>("chip-background")
private val chipActionsReference = reference<List<Action>>("chip-actions")

private val personChipTemplate = template("person-chip-template") {
    text(
        textAlignmentVertical = center,
        textAlignmentHorizontal = center,
        alignmentHorizontal = center,
        border = border(cornerRadius = 16),
        background = listOf(solidBackground(color = color("#0E000000"))),
        height = fixedSize(64),
        fontSize = 28,
        width = wrapContentSize(),
        paddings = edgeInsets(
            top = 10,
            bottom = 10,
            left = 10,
            right = 10
        ),
        actions = emptyList()
    ).defer(
        text = chipTextReference,
        fontSize = chipFontSizeReference,
        background = chipBackgroundReference,
        actions = chipActionsReference,
    )
}

fun DivScope.personChip(text: String, fontSize: Int = 28, backgroundColor: String = "#0E000000", actions: List<Action> = emptyList()) = render(
    personChipTemplate,
    chipTextReference bind text,
    chipFontSizeReference bind fontSize,
    chipBackgroundReference bind listOf(solidBackground(color = color(backgroundColor))),
    chipActionsReference bind actions,
)