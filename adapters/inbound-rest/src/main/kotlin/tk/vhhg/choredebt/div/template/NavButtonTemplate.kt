/**
 * Bottom-nav icon button template `nav-button-template`.
 *
 * Alpha follows `currentDestination`; `text` is the image URL (`divkit-asset://`).
 * Actions are typically `choredebt://nav?tab=`.
 */
package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.expression
import divkit.dsl.core.reference
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.divUrl

private val buttonActionsReference = reference<List<Action>>("button-actions")
private val buttonAlphaReference = reference<Double>("button-visibility")

private val imageUrlReference = reference<Url>("image-url")

private val navButtonTemplate = template("nav-button-template") {
//    text(
//        fontSize = 32,
//        alignmentHorizontal = center,
//        alignmentVertical = center,
//        width = matchParentSize(),
//        height = matchParentSize(),
//        border = border(cornerRadius = 16),
//        background = listOf(solidBackground(color = color("#FFBCDEF0"))),
//    ).defer(
//        text = buttonTextReference,
//        background = buttonBackgroundReference,
//        actions = buttonActionsReference,
//        alpha = buttonAlphaReference,
//    )
    column(
        alignmentHorizontal = center,
        alignmentVertical = top,
        width = matchParentSize(),
        height = matchParentSize(),
        items = listOf(
            image(
                width = fixedSize(36),
                height = fixedSize(36),
                alignmentHorizontal = center,
                alignmentVertical = top,
            ).defer(imageUrl = imageUrlReference)
        )
    ).defer(
        actions = buttonActionsReference,
        alpha = buttonAlphaReference,
    )

}

fun DivScope.navButton(
    text: String,
    //backgroundColor: String,
    actions: List<Action>,
    selectedId: String = "",
) = render(
    navButtonTemplate,
    //buttonTextReference bind text,
    //buttonBackgroundReference bind listOf(solidBackground(color = color(backgroundColor))),
    buttonActionsReference bind actions,
    buttonAlphaReference bind expression("@{currentDestination == '$selectedId' ? 1 : 0.5}"),
    imageUrlReference bind divUrl(text)
)
