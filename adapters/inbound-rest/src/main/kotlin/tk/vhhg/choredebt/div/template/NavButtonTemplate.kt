package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.reference
import divkit.dsl.scope.DivScope

private val buttonTextReference = reference<String>("button-text")
private val buttonBackgroundReference = reference<List<Background>>("button-background")
private val buttonActionsReference = reference<List<Action>>("button-actions")

private val navButtonTemplate = template("nav-button-template") {
    text(
        fontSize = 32,
        alignmentHorizontal = center,
        alignmentVertical = center,
        width = matchParentSize(),
        height = matchParentSize(),
        border = border(cornerRadius = 16),
        background = listOf(solidBackground(color = color("#FFBCDEF0"))),
        actions = listOf(action(logId = "nav_main", url = url("div-action://set_state?state_id=0/rootNavHost/main&temporary=false")))
    ).defer(
        text = buttonTextReference,
        background = buttonBackgroundReference,
        actions = buttonActionsReference,
    )
}

fun DivScope.navButton(text: String, backgroundColor: String, actions: List<Action>) = render(
    navButtonTemplate,
    buttonTextReference bind text,
    buttonBackgroundReference bind listOf(solidBackground(color = color(backgroundColor))),
    buttonActionsReference bind actions,
)