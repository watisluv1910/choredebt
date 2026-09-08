/**
 * Selectable group-member row template (stroke color tracks a boolean `sel_*` variable).
 */
package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.core.bind
import divkit.dsl.core.reference
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.DefaultColors.PRIMARY
import tk.vhhg.choredebt.div.DefaultColors.SECONDARY
import tk.vhhg.choredebt.div.onSecondaryTextColor
import tk.vhhg.choredebt.div.divColor
import tk.vhhg.choredebt.model.Person

private val memberNameRef = reference<String>("member-name")

private val selColorRef = reference<Color>("sel-color")

private val memberChoiceTemplate = template("") {
    row(
        items = text(fontSize = 28).evaluate(
            textColor = onSecondaryTextColor(),
        ).defer(text = memberNameRef).asList(),
        border = border(
            stroke = stroke(width = 2.0).defer(color = selColorRef,)
        )
    )
}

@Suppress("unused")
fun DivScope.memberChoice(
    member: Person,
    selVariable: String,
) = render(
    memberChoiceTemplate,
    memberNameRef bind member.name,
    selColorRef bind divColor("@{${selVariable} ? (primary !: $PRIMARY) : (secondary !: $SECONDARY)}")
)
