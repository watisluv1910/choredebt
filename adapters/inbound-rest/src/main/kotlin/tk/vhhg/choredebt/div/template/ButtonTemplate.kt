package tk.vhhg.choredebt.div.template


import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.reference
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope

private val buttonTextReference = reference<String>("button-text")
private val buttonActionReference = reference<Action>("button-action")

private val buttonTemplate = template("button-template") {
    text(
        alignmentHorizontal = center,
        text = "Submit",
        fontSize = 32,
        border = border(cornerRadius = 16),
        background = listOf(solidBackground(color = color("#FFBCDEF0"))),
        height = fixedSize(72),
        width = wrapContentSize(),
        paddings = edgeInsets(
            top = 16,
            bottom = 16,
            left = 16,
            right = 16
        ),
        action = action(logId = "submit_split", typed = actionDownload().evaluate(
            url = expression("split/selected/@{persons}/money/@{encodeUri(money)}/reason/@{encodeUri(reason)}")
        ))
    ).defer(
        text = buttonTextReference,
        action = buttonActionReference,
    )
}

fun DivScope.buttonTemplate(text: String, url: String) = render(
    buttonTemplate,
    buttonTextReference bind text,
    buttonActionReference bind action(
        logId = "submit_split", typed = actionDownload().evaluate(
            url = expression(url)

        )
    )
)