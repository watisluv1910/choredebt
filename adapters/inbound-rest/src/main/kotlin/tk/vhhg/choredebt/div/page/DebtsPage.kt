/**
 * DivKit debts screen: balance list (`DebtsCard`) and split / each pager (`SplitterWidget`).
 */
package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.DefaultColors.PRIMARY
import tk.vhhg.choredebt.div.DefaultColors.SECONDARY
import tk.vhhg.choredebt.div.Res
import tk.vhhg.choredebt.div.divUrl
import tk.vhhg.choredebt.div.onPrimaryTextColor
import tk.vhhg.choredebt.div.onSecondaryTextColor
import tk.vhhg.choredebt.div.template.inputField
import tk.vhhg.choredebt.div.template.wideButton
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.Gender
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import kotlin.math.absoluteValue

internal data class DebtRow(val text: String, val amount: Long)

private const val CENTS_IN_UNIT = 100

/**
 * Same wording as Telegram `MessageFormatter.balance`:
 * `{debtor} должен/должна {creditor.dative} {N,NN}`.
 *
 * @param balance pairwise net in cents
 *
 * @return Russian balance line
 */
internal fun formatBalanceLine(balance: Balance): String {
    val p1 = balance.person1
    val p2 = balance.person2
    return if (balance.amount > 0) {
        val owes = if (p2.gender == Gender.FEMALE) "должна" else "должен"
        "${p2.name} $owes ${p1.dative} ${formatBalanceAmount(balance.amount)}"
    } else {
        val owes = if (p1.gender == Gender.FEMALE) "должна" else "должен"
        "${p1.name} $owes ${p2.dative} ${formatBalanceAmount(balance.amount)}"
    }
}

private fun formatBalanceAmount(amount: Long): String =
    "%d,%02d".format(
        amount.absoluteValue / CENTS_IN_UNIT,
        amount.absoluteValue % CENTS_IN_UNIT,
    )

/**
 * Splits pairwise net balances relative to the current user into:
 *
 * - shown (type 1): debts the user owes;
 * - hidden (types 2 + 3): debts owed to the user, and debts between other members.
 *
 * `Balance(person1, person2, amount)` with `person1.id < person2.id` and
 * **positive `amount` meaning `person2` owes `person1`** (verified against
 * `DebtRepositoryImpl.sortWithPersonFirst`, which sorts a positive amount with the current
 * user as `person2` first — i.e. the user is the debtor).
 *
 * @param userId viewer
 * @param balances pairwise nets
 *
 * @return shown rows, then hidden rows
 */
internal fun classifyDebts(
    userId: PersonId,
    balances: List<Balance>,
): Pair<List<DebtRow>, List<DebtRow>> {
    val shown = mutableListOf<DebtRow>()
    val hidden = mutableListOf<DebtRow>()
    for (balance in balances) {
        if (balance.amount == 0L) continue
        val text = formatBalanceLine(balance)
        val absAmount = balance.amount.absoluteValue
        val person1 = balance.person1
        val person2 = balance.person2
        when {
            person1.id == userId ->
                if (balance.amount > 0) {
                    hidden += DebtRow(text, absAmount)
                } else {
                    shown += DebtRow(text, absAmount)
                }

            person2.id == userId ->
                if (balance.amount > 0) {
                    shown += DebtRow(text, absAmount)
                } else {
                    hidden += DebtRow(text, absAmount)
                }

            else -> hidden += DebtRow(text, absAmount)
        }
    }
    return shown to hidden
}

/** Shown + hidden debts in one card. `showHidden` is provided by an external controller. */
//internal fun DivScope.DebtsCard(
//    userId: PersonId,
//    balances: List<Balance>,
//): Div = container(
//    id = "debtsCard",
//    orientation = vertical,
//    width = matchParentSize(),
//    items = listOf(
//        ShownDebts(userId, balances),
//        HiddenDebts(userId, balances),
//    ),
//)

/**
 * Balances card: opaque buttons for debts the user owes, faded buttons for other nets.
 *
 * Tapping a shown row copies the amount into variable `money` and to the clipboard, then
 * `choredebt://notify`. Hidden rows only copy and notify. An empty list shows
 * [tk.vhhg.choredebt.div.Res.no_debts].
 *
 * @param userId viewer
 * @param balances pairwise nets
 *
 * @return DivKit column
 */
internal fun DivScope.DebtsCard(
    userId: PersonId,
    balances: List<Balance>,
): Div {
    val (shown, hidden) = classifyDebts(userId, balances)
    return column(
        itemSpacing = 16,
        paddings = edgeInsets(all = 16),
        items = buildList {
            shown.forEach { row ->
                val amountStr = (row.amount / 100.0).toString()
                add(wideButton(
                    text = row.text,
                    actions = listOf(
                        action(
                            logId = "move_amount",
                            typed = actionSetVariable(
                                variableName = "money",
                                value = stringValue(value = amountStr)
                            )
                        ),
                        copyAmountAction(amountStr),
                        copiedToastAction(),
                    )
                ))
            }
            hidden.forEach { row ->
                val amountStr = (row.amount / 100.0).toString()
                add(
                    wideButton(
                        text = row.text,
                        actions = listOf(
                            copyAmountAction(amountStr),
                            copiedToastAction(),
                        )
                    ) + textProps(
                        alpha = 0.5
                    )
                )
            }
            if (isEmpty()) {
                add(text(
                    text = Res.no_debts.ru,
                    width = matchParentSize(),
                    textAlignmentHorizontal = center,
                    fontSize = 16
                ).evaluate(
                    textColor = onPrimaryTextColor(),
                ))
            }
        }
    )
//    return container(
//        paddings = edgeInsets(all = 16),
//        id = "debtsCard",
//        orientation = vertical,
//        width = matchParentSize(),
//        items = buildList {
//            shown.forEach { row ->
//                add(
//                    row(
//                        border = border(
//                            stroke = stroke(
//                                width = 2.0
//                            ).evaluate(
//                                color = expression("@{secondary !: $SECONDARY}")
//                            ),
//                            cornerRadius = 16,
//                        ),
//                        paddings = edgeInsets(all=4),
//                        items = text(
//                            text = row.text,
//                            fontSize = 28,
//                        ).asList()
//                    )
//
//                )
//            }
//            add(text(
//                fontSize = 28,
//                alignmentHorizontal = center,
//                paddings = edgeInsets(all = 12),
//                border = border(cornerRadius = 12),
//                background = listOf(solidBackground().evaluate(color = expression("@{secondary !: $SECONDARY}"))),
//                action = action(logId = "toggle_hidden").evaluate(
//                    url = expression("div-action://set_variable?name=showHidden&value=@{!showHidden}")
//                ),
//            ).evaluate(
//                text = expression("@{showHidden ? 'Hide debts' : 'Show debts'}")
//            ))
//            add(container(
//                id = "hiddenSection",
//                orientation = vertical,
//                itemSpacing = 8,
//                items = hidden.map { row ->
//                    row(
//                        border = border(
//                            stroke = stroke(
//                                width = 2.0,
//                            ).evaluate(
//                                color = expression("@{secondary !: $SECONDARY}")
//                            ),
//                            cornerRadius = 16,
//                        ),
//                        paddings = edgeInsets(all = 4),
//                        items = text(
//                            text = row.text,
//                            fontSize = 28,
//                        ).asList()
//                    )
//                },
//            ).evaluate(
//                visibility = expression("@{showHidden ? 'visible' : 'gone'}")
//            ))
//        },
//    )
}

/** Always-visible debts: the people the current user owes (type 1). */
//internal fun DivScope.ShownDebts(
//    userId: PersonId,
//    balances: List<Balance>,
//): Div {
//    val (shown, _) = classifyDebts(userId, balances)
//    return container(
//        width = matchParentSize(),
//        contentAlignmentHorizontal = center,
//        id = "shownDebts",
//        orientation = vertical,
//        items = shown.map { row ->
//            text(
//                text = row.text,
//                fontSize = 28,
//            )
//        },
//    )
//}

/**
 * Show/hide button + hidden debts section in a single card. `showHidden` is NOT declared here;
 * it is provided by an external `DivVariableController` attached to this DivView, so the state
 * survives a full screen re-render.
 */
//internal fun DivScope.HiddenDebts(
//    userId: PersonId,
//    balances: List<Balance>,
//): Div {
//    val (_, hidden) = classifyDebts(userId, balances)
//    return container(
//        id = "hiddenDebts",
//        width = matchParentSize(),
//        contentAlignmentHorizontal = center,
//        orientation = vertical,
//        items = listOf(
//            text(
//                fontSize = 28,
//                alignmentHorizontal = center,
//                paddings = edgeInsets(all = 12),
//                border = border(cornerRadius = 12),
//                background = listOf(solidBackground(color = color("#FFBCDEF0"))),
//                action = action(logId = "toggle_hidden").evaluate(
//                    url = expression("div-action://set_variable?name=showHidden&value=@{!showHidden}")
//                ),
//            ).evaluate(
//                text = expression("@{showHidden ? 'Hide debts' : 'Show debts'}")
//            ),
//            container(
//                id = "hiddenSection",
//                orientation = vertical,
//                items = hidden.map { row ->
//                    text(
//                        text = row.text,
//                        fontSize = 28,
//                    )
//                },
//            ).evaluate(
//                visibility = expression("@{showHidden ? 'visible' : 'gone'}")
//            ),
//        ),
//    )
//}

/**
 * Split / each pager: amount, reason, and every group member as a toggle row.
 *
 * Pages call [splitterPage] with command names `split` and `each`
 * (`POST /div/command`).
 *
 * @param members group people
 *
 * @return pager
 */
internal fun DivScope.SplitterWidget(
    members: List<Person>,
): Div = pager(
    id = "pagerId",
    itemSpacing = fixedSize(value = 16),
    paddings = edgeInsets(all = 16),
    width = matchParentSize(),
    layoutMode = neighbourPageSize(neighbourPageWidth = fixedSize(value = 8)),
    items = listOf(
        splitterPage(Res.split.ru, members, "split"),
        splitterPage(Res.each.ru, members, "each"),
    ),
)

/**
 * One split or each page: amount (`money`), reason, member toggles, submit.
 *
 * @param title page heading ([tk.vhhg.choredebt.div.Res.split] / `each`)
 * @param members group people
 * @param command `split` or `each` ([tk.vhhg.choredebt.div.DivCommand] name)
 *
 * @return page container
 */
fun DivScope.splitterPage(
    title: String,
    members: List<Person>,
    command: String,
) = container(
    paddings = edgeInsets(all = 16),
    id = "id$title",
    orientation = vertical,
    border = border(cornerRadius = 16),
    background = solidBackground().evaluate(color = expression("@{secondary !: $SECONDARY}"))
        .asList(),
    contentAlignmentHorizontal = center,
    width = matchParentSize(),
    variables = listOf(
        //stringVariable(name = "money", value = ""),
        stringVariable(name = "reason", value = ""),
    ) + members.map { person ->
        booleanVariable(name = "sel_${person.id.value}", value = false)
    },
    itemSpacing = 8,
    items = listOf(
        text(width = matchParentSize(), text = title, fontSize = 24, textAlignmentHorizontal = center).evaluate(
            textColor = onSecondaryTextColor(),
        ),
        inputField(
            id = "money_field",
            textVariable = "money",
            hint = Res.how_much.ru,
            keyboardType = number
        ) + inputProps(
            selectAllOnFocus = true,
        ),
        inputField(
            id = "reason_field",
            textVariable = "reason",
            hint = Res.reason.ru,
            keyboardType = multi_line_text
        ) + inputProps(
            selectAllOnFocus = true,
        ),
        container(
            id = "members",
            orientation = vertical,
            itemSpacing = 8,
            items = members.map { person ->
                row(
                    paddings = edgeInsets(all=8),
                    width = matchParentSize(),
                    items = listOf(
                        text(
                            fontSize = 24,
                            text = person.name,
                        ).evaluate(
                            textColor = onSecondaryTextColor(),
                            alpha = expression("@{sel_${person.id.value} ? 1 : 0.3}")
                        )
                    ),
                    border = border(
                        stroke = stroke(width = 2.0).evaluate(
                            color = expression("@{sel_${person.id.value} ? (primary !: $PRIMARY) : (secondary !: $SECONDARY)}")
                        ),
                        cornerRadius = 16
                    ),
                    action = action(logId = "toggle_member", typed = actionSetVariable(
                        variableName = "sel_${person.id.value}",
                        value = booleanValue().evaluate(
                            value = expression("@{!sel_${person.id.value}}")
                        )
                    ))
                )
            },
        ),
        text(
            text = Res.submit.ru,
            fontSize = 28,
            width = wrapContentSize(),
            border = border(
                cornerRadius = 16,
            ),
            actions = listOf(
                splitSubmitAction(command, members).evaluate(
                    isEnabled = expression("@{${"len(money) != 0 && " + members.joinToString(separator = " || ", postfix = ")", prefix = "(") { "sel_${it.id.value}" }}}")
                ),
//                action(logId="clearmoney", typed = actionSetVariable(variableName = "money", value=stringValue(value=""))),
//                action(logId="clearreason", typed = actionSetVariable(variableName = "reason", value=stringValue(value="")))
            ),
            background = listOf(
                solidBackground().evaluate(
                    color = expression("@{primary !: $PRIMARY}")
                ),
            ),
            paddings = edgeInsets(start = 16, end = 16, top = 8, bottom = 8),
        ).evaluate(
            textColor = onPrimaryTextColor(),
            alpha = expression("@{${"len(money) != 0 && " + members.joinToString(separator = " || ", postfix = ")", prefix = "(") { "sel_${it.id.value}" }} ? 1 : 0.5}")
        ),
    ),
)



/**
 * Download URL in [tk.vhhg.choredebt.div.DivCommand] path form:
 * `split/amount/.../reason/.../names/...` or `each/...`.
 *
 * @param command `split` or `each`
 * @param members selected names are concatenated from `sel_<id>` variables
 *
 * @return DivKit download action posted to `POST /div/command`
 */
private fun DivScope.splitSubmitAction(command: String, members: List<Person>): Action {
    val names = members.joinToString("") { person ->
        "@{encodeUri(sel_${person.id.value} ? '${person.name},' : '')}"
    }
    val url = "$command/amount/@{encodeUri(money)}/reason/@{encodeUri(reason)}/names/$names"
    return action(
        logId = "split_submit",
        typed = actionDownload().evaluate(
            url = expression(url),
        ),
    )
}

private fun DivScope.copyAmountAction(amountStr: String): Action = action(
    logId = "clipb",
    typed = actionCopyToClipboard(
        content = contentText(value = amountStr)
    )
)

/**
 * Clipboard confirmation via `choredebt://notify`.
 *
 * @return DivKit action
 */
private fun DivScope.copiedToastAction(): Action = action(
    logId = "copied_toast",
    url = divUrl("choredebt://notify?message=${Res.copied_to_clipboard.ru}"),
)