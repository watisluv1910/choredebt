package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.template.navButton

internal data class NavItem(val id: String, val label: String)

/**
 * Bottom navigation bar served by the backend. It is a server-driven card (the item set is decided
 * here), rendered in its own DivView at the bottom of non-auth screens.
 *
 * The card imposes its own height (R3); Android wraps the DivView to that height and anchors it to
 * the bottom. Each item navigates via a `choredebt://nav?tab=<id>` action handled in app code.
 *
 * The `selected` variable (provided by an external `DivVariableController` attached to this DivView,
 * mechanism G) is referenced in each item's `visibility` expression. It is plumbed now so the
 * active-item highlight can be built on top of it later; it is deliberately NOT tied to any visual
 * effect yet.
 */
internal fun DivScope.BottomNavBar(items: List<NavItem>): Div = column(
    background = listOf(
        solidBackground().evaluate(color = expression("@{primary !: '#8FBE8F'}"))
    ),
    items = listOf(
        column(
            height = fixedSize(2),
            background = solidBackground(color = color("#000000")).asList()
        ),
        container(
            id = "bottomNav",
            orientation = horizontal,
            width = matchParentSize(),
            height = fixedSize(80),
            paddings = edgeInsets(top = 8, bottom = 8, left = 16, right = 16),
            itemSpacing = 8,
            items = items.map { item ->
                navButton(
                    text = item.label,
                    //backgroundColor = "#FFBCDEF0",
                    actions = listOf(
                        action(
                            logId = "nav_${item.id}",
                            url = url("choredebt://nav?tab=${item.id}"),
                        )
                    ),
                    selectedId = item.id,
                )
            },
        )
    )
)