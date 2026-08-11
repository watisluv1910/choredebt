package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.GetGroupPasswordService
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.debt.GetHistoryService

internal fun DivScope.RootNavHost(
    user: Pair<String, PersonId>,
    getHistoryService: GetHistoryService,
    getGroupService: GetGroupService,
    getGroupPasswordService: GetGroupPasswordService,
): Div = container(
    orientation = vertical,
    height = matchParentSize(),
    items = listOf(
        state(
            id = "rootNavHost",
            height = matchParentSize(),
            states = listOf(
                stateItem(
                    stateId = "main",
                    div = MainPage(
                        user = user,
                        getHistoryService = getHistoryService,
                        getGroupService = getGroupService,
                        getGroupPasswordService = getGroupPasswordService
                    )
                ),
                stateItem(
                    stateId = "profile",
                    div = ProfilePage(
                        user = user,
                        getGroupService = getGroupService,
                        getGroupPasswordService = getGroupPasswordService
                    )
                )
            )
        )
    )
)
