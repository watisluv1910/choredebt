package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.onPrimaryTextColor
import tk.vhhg.choredebt.div.template.labeledSwitch
import tk.vhhg.choredebt.div.template.textFieldWithHint

/**
 * Legacy login / register card (`id` `regpage`).
 *
 * Submit downloads [tk.vhhg.choredebt.div.DivCommand] `lr` with `r` or `l`
 * from the login/register switch. Prefer `NewRegisterPage` for `GET /div/auth`.
 *
 * @return DivKit tree
 */
@Suppress("unused")
internal fun DivScope.RegisterPage(): Div {
    return container(
        id = "regpage",
        variables = listOf(
            stringVariable(name = "username", value = ""),
            stringVariable(name = "password", value = ""),
            booleanVariable(name = "lr_switch", value = false),
            stringVariable(name = "grp", value = ""),
        ),
        orientation = vertical,
        items = listOf(
            textFieldWithHint(textVariable = "username", hint = "Username"),
            textFieldWithHint(textVariable = "password", hint = "Password"),
            labeledSwitch(
                leftText = "Login",
                rightText = "Register",
                switchVariable = "lr_switch"
            ),
            textFieldWithHint(textVariable = "grp", hint = "Group password (optional)"),
            text(
                fontSize = 32,
                text = "Submit",
                action = action(logId = "lr", typed = actionDownload().evaluate(
                    url = expression("lr/lr/@{encodeUri(lr_switch ? 'r' : 'l')}/username/@{encodeUri(username)}/password/@{encodeUri(password)}/grp/@{encodeUri(grp)}")
                ))
            ).evaluate(
                textColor = onPrimaryTextColor(),
            )
        )
    )
}