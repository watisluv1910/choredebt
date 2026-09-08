package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.DefaultColors.PRIMARY
import tk.vhhg.choredebt.div.divColor
import tk.vhhg.choredebt.div.divUrl
import tk.vhhg.choredebt.div.template.navButton

/**
 * One bottom-nav destination.
 *
 * @param id tab id used in `choredebt://nav?tab=`
 * @param label icon URL (`divkit-asset://...`)
 */
internal data class NavItem(val id: String, val label: String)

/**
 * Bottom navigation bar served by the backend. It is a server-driven card (the item set is decided
 * here), rendered in its own DivView at the bottom of non-auth screens.
 *
 * The card imposes its own height (R3); Android wraps the DivView to that height and anchors it to
 * the bottom. Each item navigates via a `choredebt://nav?tab=` action handled in app code.
 *
 * The `currentDestination` variable (provided by an external `DivVariableController`
 * attached to this DivView, mechanism G) is referenced in each item's alpha expression for the
 * active-tab highlight.
 *
 * @param items destinations; `navCard` uses `profile`, `debts`, `history`
 *
 * @return DivKit tree
 */
internal fun DivScope.BottomNavBar(items: List<NavItem>): Div = column(
    background = listOf(
        solidBackground().evaluate(color = expression("@{primary !: $PRIMARY}"))
    ),
    items = listOf(
        column(
            height = fixedSize(2),
            background = solidBackground(color = divColor("#000000")).asList()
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
                            url = divUrl("choredebt://nav?tab=${item.id}"),
                        ).evaluate(
                            isEnabled = expression("@{currentDestination != '${item.id}'}")
                        )
                    ),
                    selectedId = item.id,
                )
            },
        )
    )
)