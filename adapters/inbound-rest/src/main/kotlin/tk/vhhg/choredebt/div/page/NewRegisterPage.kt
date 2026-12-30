package tk.vhhg.choredebt.div.page

import divkit.dsl.scope.DivScope
import divkit.dsl.*
import divkit.dsl.core.expression
import tk.vhhg.choredebt.div.Res
import tk.vhhg.choredebt.div.divUrl
import tk.vhhg.choredebt.div.onPrimaryTextColor
import tk.vhhg.choredebt.div.template.inputField
import tk.vhhg.choredebt.div.template.wideButton

/**
 * Unauthenticated auth flow served by `GET /div/auth`.
 *
 * DivKit state `auth_flow` with `reg`, `login`, and `restore`.
 * Submit actions download [tk.vhhg.choredebt.div.DivCommand] `lr`
 * (`r` / `l` / `s`) to `PATCH /div`. Validation errors use
 * `choredebt://notify`.
 *
 * @return state container
 */
fun DivScope.NewRegisterPage() = state(
    id = "auth_flow",
    width = matchParentSize(),
    height = matchParentSize(),
    states = listOf(
        stateItem(
            stateId = "reg",
            div = regColumn()
        ),
        stateItem(
            stateId = "login",
            div = loginColumn()
        ),
        stateItem(
            stateId = "restore",
            div = restorePassword()
        ),
    )
)

/**
 * Register state: username, password, confirm.
 *
 * Download URL uses `lr/lr/r/...`. Empty fields or mismatched passwords fire
 * `choredebt://notify`.
 *
 * @return column for state `reg`
 */
fun DivScope.regColumn() = column(
    functions = listOf(
        function(
            name = "empty",
            returnType = boolean,
            body = "@{len(trim(password)) == 0 || len(trim(username)) == 0}",
            arguments = listOf(
                functionArgument(
                    name = "password",
                    type = string,
                ),
                functionArgument(
                    name = "username",
                    type = string,
                ),
            )
        )
    ),
    variables = listOf(
        stringVariable(
            name = "username",
            value = ""
        ),
        stringVariable(
            name = "password",
            value = ""
        ),
        stringVariable(
            name = "confirm",
            value = ""
        ),
    ),
    width = matchParentSize(),
    paddings = edgeInsets(all = 24),
    itemSpacing = 16,
    items = listOf(
        text(
            text = Res.registration.ru,
            textAlignmentHorizontal = center,
            width = matchParentSize(),
            fontSize = 32,
        ).evaluate(
            textColor = onPrimaryTextColor(),
        ),
        inputField(
            id = "reg_username",
            textVariable = "username",
            hint = Res.username.ru,
            fontSize = 24,
        ),
        inputField(
            id = "reg_password",
            textVariable = "password",
            hint = Res.password.ru,
            fontSize = 24,
        ) + inputProps(
            keyboardType = password
        ),
        inputField(
            id = "reg_confirm",
            textVariable = "confirm",
            hint = Res.confirm_password.ru,
            fontSize = 24,
        ) + inputProps(
            keyboardType = password
        ),
        wideButton(
            text = Res.register.ru,
            actions = listOf(
                action(
                    logId = "conf",
                    url = divUrl("choredebt://notify?message=${Res.passwords_do_not_match.ru}")
                ).evaluate(
                    isEnabled = expression("@{!empty(password, username) && password != confirm}")
                ),
                action(
                    logId = "conf2",
                    url = divUrl("choredebt://notify?message=${Res.fields_can_not_be_empty.ru}")
                ).evaluate(
                    isEnabled = expression("@{empty(password, username)}") // TODO: all other actions must include negation of this one
                ),
                action(
                    logId = "lr",
                    typed = actionDownload().evaluate(
                        url = expression("lr/lr/r/username/@{encodeUri(trim(username))}/password/@{encodeUri(trim(password))}"),
                    )
                ).evaluate(
                    isEnabled = expression("@{!empty(password, username) && password == confirm}")
                )

            )
        ),
        text(
            text = Res.already_have_an_account.ru,
            width = matchParentSize(),
            textAlignmentHorizontal = center,
            height = fixedSize(32),
            fontSize = 16,
            action = action(
                logId = "login",
                typed = actionSetState(stateId = "0/auth_flow/login")
            )
        ).evaluate(
            textColor = onPrimaryTextColor(),
        )
    )
)

/**
 * Restore-password state: asks for a username and mails a reset link.
 *
 * Download URL uses `lr/lr/s/...`. An empty field fires `choredebt://notify`.
 *
 * @return column for state `restore`
 */
fun DivScope.restorePassword() = column(
    variables = listOf(
        stringVariable(
            name = "username",
            value = "",
        ),
    ),
    width = matchParentSize(),
    paddings = edgeInsets(all = 24),
    itemSpacing = 16,
    items = listOf(
        text(
            text = Res.password_restoration.ru,
            textAlignmentHorizontal = center,
            width = matchParentSize(),
            fontSize = 32,
        ).evaluate(
            textColor = onPrimaryTextColor(),
        ),
        inputField(
            id = "reg_username",
            textVariable = "username",
            hint = Res.username.ru,
            fontSize = 24,
        ),
        wideButton(
            text = Res.send_reset_letter.ru,
            actions = listOf(
                action(
                    logId = "lr",
                    typed = actionDownload().evaluate(
                        url = expression("lr/lr/s/username/@{encodeUri(trim(username))}"),
                    )
                ).evaluate(
                    isEnabled = expression("@{len(trim(username)) != 0}"),
                ),
                action(
                    logId = "conf2",
                    url = divUrl("choredebt://notify?message=${Res.fields_can_not_be_empty.ru}")
                ).evaluate(
                    isEnabled = expression("@{len(trim(username)) == 0}")
                ),
            )
        ),
        text(
            text = Res.dont_have_an_account.ru,
            width = matchParentSize(),
            textAlignmentHorizontal = center,
            height = fixedSize(32),
            fontSize = 16,
            action = action(
                logId = "login",
                typed = actionSetState(stateId = "0/auth_flow/reg")
            )
        ).evaluate(
            textColor = onPrimaryTextColor(),
        ),
        text(
            text = Res.already_have_an_account.ru,
            width = matchParentSize(),
            textAlignmentHorizontal = center,
            height = fixedSize(32),
            fontSize = 16,
            action = action(
                logId = "login",
                typed = actionSetState(stateId = "0/auth_flow/login")
            )
        ).evaluate(
            textColor = onPrimaryTextColor(),
        )
    )
)

/**
 * Login state.
 *
 * Download URL uses `lr/lr/l/...`. Empty fields fire `choredebt://notify`.
 *
 * @return column for state `login`
 */
fun DivScope.loginColumn() = column(
    variables = listOf(
        stringVariable(
            name = "username",
            value = ""
        ),
        stringVariable(
            name = "password",
            value = ""
        ),
    ),
    width = matchParentSize(),
    paddings = edgeInsets(all = 24),
    itemSpacing = 16,
    items = listOf(
        text(
            text = Res.login.ru,
            textAlignmentHorizontal = center,
            width = matchParentSize(),
            fontSize = 32,
        ).evaluate(
            textColor = onPrimaryTextColor(),
        ),
        inputField(
            id = "reg_username",
            textVariable = "username",
            hint = Res.username.ru,
            fontSize = 24,
        ),
        inputField(
            id = "reg_password",
            textVariable = "password",
            hint = Res.password.ru,
            fontSize = 24,
        ) + inputProps(
            keyboardType = password
        ),
        wideButton(
            text = Res.log_in.ru,
            actions = listOf(
                action(
                    logId = "conf2",
                    url = divUrl("choredebt://notify?message=${Res.fields_can_not_be_empty.ru}")
                ).evaluate(
                    isEnabled = expression("@{len(trim(username)) == 0}")
                ),
                action(
                    logId = "conf_pwd",
                    url = divUrl("choredebt://notify?message=${Res.password_can_not_be_empty.ru}")
                ).evaluate(
                    isEnabled = expression("@{len(trim(username)) != 0 && len(trim(password)) == 0}")
                ),
                action(
                    logId = "lr", typed = actionDownload().evaluate(
                        url = expression("lr/lr/l/username/@{encodeUri(trim(username))}/password/@{encodeUri(trim(password))}")
                    )
                ).evaluate(
                    isEnabled = expression("@{len(trim(password)) != 0 && len(trim(username)) != 0}")
                )
            )
        ),
        text(
            text = Res.dont_have_an_account.ru,
            width = matchParentSize(),
            textAlignmentHorizontal = center,
            height = fixedSize(32),
            fontSize = 16,
            action = action(
                logId = "login",
                typed = actionSetState(stateId = "0/auth_flow/reg")
            )
        ).evaluate(
            textColor = onPrimaryTextColor(),
        ),
        text(
            text = Res.forgot_password.ru,
            width = matchParentSize(),
            textAlignmentHorizontal = center,
            height = fixedSize(32),
            fontSize = 16,
            action = action(
                logId = "login",
                typed = actionSetState(stateId = "0/auth_flow/restore")
            )
        ).evaluate(
            textColor = onPrimaryTextColor(),
        )
    )
)