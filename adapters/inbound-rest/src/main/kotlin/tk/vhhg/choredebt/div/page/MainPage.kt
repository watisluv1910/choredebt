package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.template.buttonTemplate
import tk.vhhg.choredebt.div.template.numberField
import tk.vhhg.choredebt.div.template.textFieldWithHint
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.GetGroupPasswordService
import tk.vhhg.choredebt.service.GetGroupService
import tk.vhhg.choredebt.service.debt.GetHistoryService

internal fun DivScope.MainPage(
    user: Pair<String, PersonId>,
    getHistoryService: GetHistoryService,
    getGroupService: GetGroupService,
    getGroupPasswordService: GetGroupPasswordService,
): Div = gallery(
    reuseId = "mainpage_reuse",
    id="mainpage",
    height = matchParentSize(),
    variables = listOf(
        stringVariable(name = "money", value = ""),
        stringVariable(name = "reason", value = ""),
        arrayVariable(
            name = "persons",
            value = getGroupService(user.second).map { mapOf("name" to it.name) } + listOf(mapOf("name" to "↻"))
        ),
//        arrayVariable(
//            name = "transactions",
//            value = listOf(mapOf("type" to "placeholder")) + getHistoryService(user.second, 1)
//                .groupBy { it.transactionId }
//                .map { (_, ops) ->
//                    val reason = ops.first().reason
//                    val total = ops.sumOf { it.amount }
//                    val participantNames = ops.flatMap { listOf(it.person1.name, it.person2.name) }.distinct()
//                    val eachAmount = total / participantNames.size
//                    mapOf(
//                        "reason" to "Transaction for $reason",
//                        "total" to "Total: $total",
//                        "eachAmount" to "Each pays: $eachAmount",
//                        "participants" to "Participants: ${participantNames.joinToString(", ")}"
//                    )
//                }
//        )
    ),
    orientation = vertical,
    items = getHistoryService(user.second, 1).takeLast(3).map {
        text(text = "${it.id}", reuseId = "tx${it.id}", id="tx_${it.id}")
    } + listOf(text(text="", id="phr")) + listOf(

//        container(
//            reuseId = "txnPlh_reuse",
//            id = "txnPlaceholder",
//            orientation = vertical,
//            itemBuilder = collectionItemBuilder(
//                dataElementName = "item",
//                prototypes = listOf(
//                    collectionItemBuilderPrototype(
//                        div = container(
//                            reuseId = "index0",
//                            height = fixedSize(4),
//                            background = listOf(solidBackground(color = color("#FF0000")))
//                        )
//                    ).evaluate(
//                        selector = expression("@{index == 0}")
//                    ),
//                    collectionItemBuilderPrototype(
//                        div = container(
//                            reuseId = "@{item.getString('txId')}",
//                            orientation = vertical,
//                            background = listOf(solidBackground(color = color("#1A000000"))),
//                            border = border(cornerRadius = 12),
//                            paddings = edgeInsets(all = 12),
//                            itemSpacing = 8,
//                            items = listOf(
//                                text(
//                                    reuseId = "txt1",
//                                    fontSize = 28,
//                                    fontWeight = bold
//                                ).evaluate(
//                                    text = expression("@{item.getString('reason')}")
//                                ),
//                                text(
//                                    reuseId = "txt2",
//                                    fontSize = 24
//                                ).evaluate(
//                                    text = expression("@{item.getString('total')}")
//                                ),
//                                text(
//                                    reuseId="txt3",
//                                    fontSize = 24
//                                ).evaluate(
//                                    text = expression("@{item.getString('eachAmount')}")
//                                ),
//                                text(
//                                    reuseId="txt4",
//                                    fontSize = 24
//                                ).evaluate(
//                                    text = expression("@{item.getString('participants')}")
//                                )
//                            )
//                        )
//                    ).evaluate(
//                        selector = expression("@{index > 0}")
//                    )
//                )
//            ).evaluate(
//                data = expression("@{transactions}")
//            )
//        ),
        //container(id = "sparePatchTarget", orientation = vertical, height = fixedSize(0)),
        container(
            reuseId = "members",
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
            itemBuilder = collectionItemBuilder(
                dataElementName = "item",
                prototypes = listOf(
                    collectionItemBuilderPrototype(
                        div = text(
                            reuseId = "member_@{item.getString('name')}",
                            textAlignmentVertical = center,
                            textAlignmentHorizontal = center,
                            alignmentHorizontal = center,
                            border = border(cornerRadius = 16),
                            background = listOf(solidBackground(color = color("#0E000000"))),
                            height = fixedSize(64),
                            fontSize = 32,
                            width = wrapContentSize(),
                            paddings = edgeInsets(
                                top = 10,
                                bottom = 10,
                                left = 10,
                                right = 10
                            ),
action = action(logId="remove_person", typed = actionArrayRemoveValue(variableName = "persons").evaluate(
                                            index = expression("@{index}")
                                        )),
                        ).evaluate(
                            text = expression("@{item.getString('name')}")
                        )
                    ).evaluate(
                        selector = expression("@{index != len(persons) - 1}")
                    ),
                    collectionItemBuilderPrototype(
                        div = text(
                            reuseId = "refresh_members",
                            textAlignmentVertical = center,
                            textAlignmentHorizontal = center,
                            alignmentHorizontal = center,
                            border = border(cornerRadius = 16),
                            background = listOf(solidBackground(color = color("#0E000000"))),
                            height = fixedSize(64),
                            fontSize = 32,
                            width = wrapContentSize(),
                            paddings = edgeInsets(
                                top = 10,
                                bottom = 10,
                                left = 10,
                                right = 10
                            ),
                            action = action(logId = "remove_person").evaluate(
                                url = expression("div-action://download?url=reset_persons")
                            )
                        ).evaluate(
                            text = expression("@{item.getString('name')}")
                        )
                    ).evaluate(
                        selector = expression("@{index == len(persons) - 1}")
                    )
                )
            ).evaluate(
                data = expression("@{persons}")
            )
        ),
        text(text = "@{len(transactions)}", reuseId="len_tx"),
        numberField(textVariable = "money", hint = "amount") + inputProps(reuseId = "nf_reuse"),
        textFieldWithHint(textVariable = "reason", hint = "reason") + inputProps(reuseId = "tfh_reuse"),
        text(
            text = "Debug Insert",
            fontSize = 32,
            alignmentHorizontal = center,
            border = border(cornerRadius = 16),
            background = listOf(solidBackground(color = color("#FFFFC0C0"))),
            height = fixedSize(72),
            width = wrapContentSize(),
            paddings = edgeInsets(top = 16, bottom = 16, left = 16, right = 16),
            action = action(logId = "debug_insert", typed = actionArrayInsertValue(
                value = dictValue(
                    value = mapOf(
                        "reason" to "Transaction for debug",
                        "total" to "Total: 100",
                        "eachAmount" to "Each pays: 25",
                        "participants" to "Participants: Alice, Bob, Charlie, Dave"
                    )
                ),
                variableName = "transactions"
            ).evaluate(
                index = expression("@{len(transactions)}")
            ))
        ),
        buttonTemplate(
            text = "Submit",
            url = "split/selected/@{persons}/money/@{encodeUri(money)}/reason/@{encodeUri(reason)}"
        ) + textProps(reuseId = "b_reuse"),

    )
)