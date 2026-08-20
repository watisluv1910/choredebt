package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.template.numberField
import tk.vhhg.choredebt.div.template.textFieldWithHint
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId

internal data class DebtRow(val text: String)

/**
 * Splits pairwise net balances relative to the current user into:
 * - shown (type 1): debts the user owes;
 * - hidden (types 2 + 3): debts owed to the user, and debts between other members.
 *
 * `Balance(person1, person2, amount)` with `person1.id < person2.id` and
 * **positive `amount` meaning `person2` owes `person1`** (verified against
 * `DebtRepositoryImpl.sortWithPersonFirst`, which sorts a positive amount with the current user as
 * `person2` first — i.e. the user is the debtor).
 */
internal fun classifyDebts(
    userId: PersonId,
    balances: List<Balance>,
): Pair<List<DebtRow>, List<DebtRow>> {
    val shown = mutableListOf<DebtRow>()
    val hidden = mutableListOf<DebtRow>()
    for (balance in balances) {
        if (balance.amount == 0L) continue
        val person1 = balance.person1
        val person2 = balance.person2
        when {
            person1.id == userId ->
                if (balance.amount > 0) {
                    hidden += DebtRow("${person2.name} owes you: ${balance.amount}")
                } else {
                    shown += DebtRow("You owe ${person2.name}: ${-balance.amount}")
                }

            person2.id == userId ->
                if (balance.amount > 0) {
                    shown += DebtRow("You owe ${person1.name}: ${balance.amount}")
                } else {
                    hidden += DebtRow("${person1.name} owes you: ${-balance.amount}")
                }

            else ->
                if (balance.amount > 0) {
                    hidden += DebtRow("${person2.name} owes ${person1.name}: ${balance.amount}")
                } else {
                    hidden += DebtRow("${person1.name} owes ${person2.name}: ${-balance.amount}")
                }
        }
    }
    return shown to hidden
}

/** Shown + hidden debts in one card. `showHidden` is provided by an external controller. */
internal fun DivScope.DebtsCard(
    userId: PersonId,
    balances: List<Balance>,
): Div = container(
    id = "debtsCard",
    orientation = vertical,
    width = matchParentSize(),
    items = listOf(
        ShownDebts(userId, balances),
        HiddenDebts(userId, balances),
    ),
)

/** Always-visible debts: the people the current user owes (type 1). */
internal fun DivScope.ShownDebts(
    userId: PersonId,
    balances: List<Balance>,
): Div {
    val (shown, _) = classifyDebts(userId, balances)
    return container(
        width = matchParentSize(),
        contentAlignmentHorizontal = center,
        id = "shownDebts",
        orientation = vertical,
        items = shown.map { row ->
            text(
                text = row.text,
                fontSize = 28,
            )
        },
    )
}

/**
 * Show/hide button + hidden debts section in a single card. `showHidden` is NOT declared here;
 * it is provided by an external `DivVariableController` attached to this DivView, so the state
 * survives a full screen re-render.
 */
internal fun DivScope.HiddenDebts(
    userId: PersonId,
    balances: List<Balance>,
): Div {
    val (_, hidden) = classifyDebts(userId, balances)
    return container(
        id = "hiddenDebts",
        width = matchParentSize(),
        contentAlignmentHorizontal = center,
        orientation = vertical,
        items = listOf(
            text(
                fontSize = 28,
                alignmentHorizontal = center,
                paddings = edgeInsets(all = 12),
                border = border(cornerRadius = 12),
                background = listOf(solidBackground(color = color("#FFBCDEF0"))),
                action = action(logId = "toggle_hidden").evaluate(
                    url = expression("div-action://set_variable?name=showHidden&value=@{!showHidden}")
                ),
            ).evaluate(
                text = expression("@{showHidden ? 'Hide debts' : 'Show debts'}")
            ),
            container(
                id = "hiddenSection",
                orientation = vertical,
                items = hidden.map { row ->
                    text(
                        text = row.text,
                        fontSize = 28,
                    )
                },
            ).evaluate(
                visibility = expression("@{showHidden ? 'visible' : 'gone'}")
            ),
        ),
    )
}

/** Split widget: amount, reason, and every group member with a checkbox (`switch`). */
internal fun DivScope.SplitterWidget(
    userId: PersonId,
    members: List<Person>,
): Div = pager(
    itemSpacing = fixedSize(value = 16),
    paddings = edgeInsets(all = 16),
    width = matchParentSize(),
    layoutMode = neighbourPageSize(neighbourPageWidth = fixedSize(value = 8)),
    items = listOf(
        container(
            paddings = edgeInsets(all = 16),
            id = "splitter",
            orientation = vertical,
            border = border(
                cornerRadius = 16,
            ),
            background = solidBackground(
                color = color("#FF11DD22")
            ).asList(),
            contentAlignmentHorizontal = center,
            width = matchParentSize(),
            variables = listOf(
                stringVariable(name = "money", value = ""),
                stringVariable(name = "reason", value = ""),
            ) + members.map { person ->
                booleanVariable(name = "sel_${person.id.value}", value = false)
            },
            items = listOf(
                numberField(textVariable = "money", hint = "amount"),
                textFieldWithHint(textVariable = "reason", hint = "reason"),
                container(
                    id = "members",
                    orientation = vertical,
                    items = members.map { person ->
                        row(
                            items = listOf(
                                text(text = person.name, fontSize = 28),
                                switch(isOnVariable = "sel_${person.id.value}", width = wrapContentSize()),
                            ),
                        )
                    },
                ),
                text(
                    text = "Split",
                    fontSize = 28,
                    width = wrapContentSize(),
                    border = border(
                        cornerRadius = 16,
                    ),
                    action = splitSubmitAction(members),
                    background = listOf(
                        solidBackground(color = color("#FFBCDEF0")),
                    ),
                    paddings = edgeInsets(all = 16),
                ),
            ),
        ),
        container(
            id = "splitter",
            orientation = vertical,
            contentAlignmentHorizontal = center,
            width = matchParentSize(),
            variables = listOf(
                stringVariable(name = "money", value = ""),
                stringVariable(name = "reason", value = ""),
            ) + members.map { person ->
                booleanVariable(name = "sel_${person.id.value}", value = false)
            },
            items = listOf(
                numberField(textVariable = "money", hint = "amount"),
                textFieldWithHint(textVariable = "reason", hint = "reason"),
                container(
                    id = "members",
                    orientation = vertical,
                    items = members.map { person ->
                        row(
                            items = listOf(
                                text(text = person.name, fontSize = 28),
                                switch(isOnVariable = "sel_${person.id.value}"),
                            ),
                        )
                    },
                ),
                text(
                    text = "Split",
                    fontSize = 28,
                    alignmentHorizontal = center,
                    action = splitSubmitAction(members),
                ),
            ),
        )
    ),
)


/** Download URL in `DivCommand` path form: `split/amount/.../reason/.../names/...`. */
private fun DivScope.splitSubmitAction(members: List<Person>) = action(
    logId = "split_submit",
    typed = actionDownload().evaluate(
        url = expression(splitCommandUrl(members)),
    ),
)

private fun splitCommandUrl(members: List<Person>): String {
    val names = members.joinToString("") { person ->
        "@{encodeUri(sel_${person.id.value} ? '${person.name},' : '')}"
    }
    return "split/amount/@{encodeUri(money)}/reason/@{encodeUri(reason)}/names/$names"
}