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
                        itemBuilder = collectionItemBuilder(
                            dataElementName = "item",
                            prototypes = listOf(
                                collectionItemBuilderPrototype(
                                    div = text(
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
                                        action = action(
                                            logId = "rm",
                                            url = url("div-action://download?url=${person.name}")
                                        )
                                    ).evaluate(
                                        visibility = expression("@{item.getBoolean('vis') ? 'visible' : 'gone'}"),
                                        text = expression("@{item.getString('name')}"),
                                    )
                                )
                            )
                        ).evaluate(
                            data = expression("@{persons}")
                        )
                    ),
