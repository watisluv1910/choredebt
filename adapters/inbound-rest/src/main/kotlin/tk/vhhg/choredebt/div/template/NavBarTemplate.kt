package tk.vhhg.choredebt.div.template

import divkit.dsl.*
import divkit.dsl.scope.DivScope

fun DivScope.NavBar() = container(
    orientation = horizontal,
    height = fixedSize(80),
    width = matchParentSize(),
    paddings = edgeInsets(top = 8, bottom = 8, left = 16, right = 16),
    itemSpacing = 8,
    items = listOf(
        navButton(
            text = "Main",
            backgroundColor = "#FFBCDEF0",
            actions = listOf(action(
                logId = "nav_main",
                url = url("div-action://set_state?state_id=0/rootNavHost/main&temporary=false")
            ))
        ),
        navButton(
            text = "Profile",
            backgroundColor = "#FFD0B0D0",
            actions = listOf(action(
                logId = "nav_profile",
                url = url("div-action://set_state?state_id=0/rootNavHost/profile&temporary=false")
            ))
        )
    )
)