/**
 * Former DivKit `splitter` template; the body is commented out.
 *
 * Live split / each UI is `SplitterWidget` in `DebtsPage.kt`, posting
 * `split` / `each` to `POST /div/command`.
 */
package tk.vhhg.choredebt.div.template

//package tk.vhhg.choredebt.div.template
//
//import divkit.dsl.*
//import divkit.dsl.core.bind
//import divkit.dsl.core.expression
//import divkit.dsl.core.reference
//import divkit.dsl.scope.DivScope
//import tk.vhhg.choredebt.div.DefaultColors
//import tk.vhhg.choredebt.div.DefaultColors.PRIMARY
//import tk.vhhg.choredebt.model.Person
//
//private val membersRef = reference<List<Div>>("members")
//
//private val variablesRef = reference<List<Variable>>("variables")
//private val splitActionRef = reference<Action>("split-action-ref")
//
//private val splitterTemplate = template("splitter") {
//    container(
//        paddings = edgeInsets(all = 16),
//        id = "splitter",
//        orientation = vertical,
//        border = border(
//            cornerRadius = 16,
//        ),
//        background = solidBackground().evaluate(color = expression("@{secondary !: '#B6D3A5'}")).asList(),
//        contentAlignmentHorizontal = center,
//        width = matchParentSize(),
//        items = listOf(
//            inputField(textVariable = "money", hint = "amount", keyboardType = number),
//            inputField(textVariable = "reason", hint = "reason", keyboardType = single_line_text),
//            container(
//                id = "members",
//                orientation = vertical,
//            ).defer(
//                items = membersRef
//            ),
//            text(
//                text = "Split",
//                fontSize = 28,
//                width = wrapContentSize(),
//                border = border(
//                    cornerRadius = 16,
//                ),
//                background = listOf(
//                    solidBackground().evaluate(
//                        color = expression("@{primary !: $PRIMARY}")
//                    ),
//                ),
//                paddings = edgeInsets(all = 16),
//            ).defer(
//                action = splitActionRef
//            ),
//        ),
//    ).defer(
//        variables = variablesRef
//    )
//}
//
//fun DivScope.splitter(members: List<Person>) = render(
//    splitterTemplate,
//    membersRef bind members.map { person ->
//        memberChoice(person, "sel_${person.id.value}")
//    },
//    variablesRef bind listOf(
//        stringVariable(name = "money", value = ""),
//        stringVariable(name = "reason", value = ""),
//    ) + members.map { person ->
//        booleanVariable(name = "sel_${person.id.value}", value = false)
//    },
//    splitActionRef bind action(
//        logId = "split_submit",
//        typed = actionDownload().evaluate(
//            url = expression(splitCommandUrl(members)),
//        ),
//    )
//)
//private fun splitCommandUrl(members: List<Person>): String {
//    val names = members.joinToString("") { person ->
//        "@{encodeUri(sel_${person.id.value} ? '${person.name},' : '')}"
//    }
//    return "split/amount/@{encodeUri(money)}/reason/@{encodeUri(reason)}/names/$names"
//}