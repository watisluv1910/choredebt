package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.model.DebtOperation
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.GetGroupPasswordService
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.debt.GetHistoryService

internal fun DivScope.OldMainPage(
    user: Pair<String, PersonId>,
    getHistoryService: GetHistoryService,
    getGroupService: GetGroupService,
    getGroupPasswordService: GetGroupPasswordService,
): Div = state(
    states = listOf(
        stateItem(
            stateId = "main",
            div = gallery(
                variables = listOf(
                    stringVariable(name = "money", value = ""),
                    stringVariable(name = "reason", value = ""),
                    arrayVariable(
                        name = "",
                        value = getGroupService(user.second).map {
                            mapOf(it.name to true)
                        }
                    )
                ),
                orientation = vertical,
                items = listOf(
                    container(
                        orientation = vertical,
                        items = getHistoryService(user.second, 1).map { op: DebtOperation ->
                            text(
                                text = "${op.person1.name} ${op.person2.name}, ${op.amount} (${op.reason})",
                                textAlignmentVertical = center,
                                textAlignmentHorizontal = center,
                                alignmentHorizontal = center
                            )
                        }
                    ),
                    container(
                        layoutMode = wrap,
                        paddings = edgeInsets(
                            top = 16,
                            bottom = 16,
                            left = 16,
                            right = 16
                        ),
                        itemSpacing = 4,
                        lineSpacing = 4,
                        orientation = horizontal,
                        items = getGroupService(user.second).map { person: Person ->
                            text(
                                id = person.name,
                                text = person.name,
                                textAlignmentVertical = center,
                                textAlignmentHorizontal = center,
                                alignmentHorizontal = center,
                                border = border(
                                    cornerRadius = 16
                                ),
                                background = listOf(
                                    solidBackground(color = color("#0E000000"))
                                ),
                                height = fixedSize(64),
                                fontSize = 32,
                                width = wrapContentSize(),
                                paddings = edgeInsets(
                                    top = 10,
                                    bottom = 10,
                                    left = 10,
                                    right = 10
                                ),
                                action = action(
                                    logId = "rm",
                                    url = url("div-action://download?url=${person.name}")
                                )
                            )
                        } + listOf(
                            text(
                                text = "↻",
                                fontSize = 32,
                                alignmentHorizontal = center,
                                alignmentVertical = center,
                                textAlignmentHorizontal = center,
                                textAlignmentVertical = center,
                                width = fixedSize(64),
                                height = fixedSize(64),
                                border = border(cornerRadius = 16),
                                background = listOf(
                                    solidBackground(color = color("#0E000000"))
                                ),
                            )
                        )
                    ),
                    input(
                        textVariable = "money",
                        keyboardType = number,
                        fontSize = 32,
                        hintText = "amount",
                        alignmentHorizontal = center,
                        width = wrapContentSize(),
                        textAlignmentHorizontal = center,
                        paddings = edgeInsets(
                            top = 10,
                            bottom = 10,
                            left = 10,
                            right = 10
                        )
                    ),
                    input(
                        textVariable = "reason",
                        fontSize = 32,
                        hintText = "reason",
                        alignmentHorizontal = center,
                        width = wrapContentSize(),
                        textAlignmentHorizontal = center,
                        paddings = edgeInsets(
                            top = 10,
                            bottom = 10,
                            left = 10,
                            right = 10
                        )
                    ),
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
                        actions = listOf(action(
                            logId = "submit",
                            url = url("div-action://download?url=split/${user.first}")
                        ))
                    )
                )
            )
        ),
        stateItem(
            stateId = "profile",
            div = container(orientation = vertical, items = listOf(
                container(orientation = horizontal, items = listOf(

                ), alignmentHorizontal = end),
            ))
        )
    )
)
