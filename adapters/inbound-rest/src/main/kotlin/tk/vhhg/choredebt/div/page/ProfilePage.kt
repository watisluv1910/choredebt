package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.DefaultColors.ERROR
import tk.vhhg.choredebt.div.DefaultColors.NO_ERROR
import tk.vhhg.choredebt.div.DefaultColors.ON_PRIMARY
import tk.vhhg.choredebt.div.DefaultColors.ON_SECONDARY
import tk.vhhg.choredebt.div.DefaultColors.PRIMARY
import tk.vhhg.choredebt.div.DefaultColors.SECONDARY
import tk.vhhg.choredebt.div.Res
import tk.vhhg.choredebt.div.divColor
import tk.vhhg.choredebt.div.divUrl
import tk.vhhg.choredebt.div.onSecondaryTextColor
import tk.vhhg.choredebt.model.Theme
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Authenticated profile card (`id` `profilePage`).
 *
 * Shows username, group invitation link (copy + `choredebt://notify`), theme squares
 * (`choredebt://set-theme`), and logout via download `logout`
 * (server answers with `choredebt://drop-tokens`).
 *
 * @param username display name
 * @param invitationUrl link that lets other people join the group
 * @param themes palettes from the database, shown after [defaultTheme]
 *
 * @return DivKit tree
 */
internal fun DivScope.ProfilePage(
    username: String,
    invitationUrl: String,
    themes: List<Theme>,
): Div {
    val palettes = listOf(defaultTheme()) + themes
    return container(
        id = "profilePage",
        orientation = vertical,
        width = matchParentSize(),
        paddings = edgeInsets(all = 16),
        contentAlignmentHorizontal = center,
        itemSpacing = 16,
        items = listOf(
            column(
                width = matchParentSize(),
                paddings = edgeInsets(all = 16),
                itemSpacing = 8,
                background = listOf(
                    solidBackground().evaluate(
                        color = expression("@{secondary !: $SECONDARY}")
                    )
                ),
                border = border(cornerRadius = 16),
                items = listOf(
                    text(text = Res.your_username.ru, fontSize = 16).evaluate(
                        textColor = onSecondaryTextColor(),
                    ),
                    text(
                        text = username,
                        width = matchParentSize(),
                        paddings = edgeInsets(all = 8),
                        fontSize = 32,
                        border = border(
                            cornerRadius = 16,
                            stroke = stroke(width = 2.0).evaluate(
                                color = expression("@{primary !: $PRIMARY}")
                            )
                        )
                    ).evaluate(
                        textColor = onSecondaryTextColor(),
                    )
                )
            ),
            column(
                width = matchParentSize(),
                paddings = edgeInsets(all = 16),
                itemSpacing = 8,
                background = listOf(
                    solidBackground().evaluate(
                        color = expression("@{secondary !: $SECONDARY}")
                    )
                ),
                border = border(cornerRadius = 16),
                items = listOf(
                    text(text = Res.invitation_link.ru, fontSize = 16).evaluate(
                        textColor = onSecondaryTextColor(),
                    ),
                    container(
                        width = matchParentSize(),
                        paddings = edgeInsets(all = 8),
                        border = border(
                            cornerRadius = 16,
                            stroke = stroke(width = 2.0).evaluate(
                                color = expression("@{primary !: $PRIMARY}")
                            )
                        ),
                        items = listOf(
                            text(
                                text = invitationUrl,
                                width = matchParentSize(),
                                fontSize = 16,
                            ).evaluate(
                                textColor = onSecondaryTextColor(),
                            )
                        ),
                        actions = listOf(
                            action(
                                logId = "copy_invitation",
                                typed = actionCopyToClipboard(
                                    content = contentText(value = invitationUrl)
                                )
                            ),
                            action(
                                logId = "copied_toast",
                                url = divUrl("choredebt://notify?message=${Res.copied_to_clipboard.ru}"),
                            ),
                        ),
                    )
                )
            ),
            column(
                width = matchParentSize(),
                paddings = edgeInsets(all = 16),
                itemSpacing = 8,
                background = listOf(
                    solidBackground().evaluate(
                        color = expression("@{secondary !: $SECONDARY}")
                    )
                ),
                border = border(cornerRadius = 16),
                items = listOf(
                    text(text = Res.theme.ru, fontSize = 16).evaluate(
                        textColor = onSecondaryTextColor(),
                    ),
                    container(
                        orientation = horizontal,
                        width = matchParentSize(),
                        itemSpacing = 8,
                        background = listOf(
                            solidBackground().evaluate(
                                color = expression("@{primary !: $PRIMARY}")
                            )
                        ),
                        border = border(cornerRadius = 16),
                        contentAlignmentHorizontal = space_around,
                        paddings = edgeInsets(all = 16),
                        items = palettes.map { themeSquare(it) },
                    ),
                )
            ),
            text(
                text = Res.logout.ru,
                fontSize = 32,
                width = wrapContentSize(),
                border = border(cornerRadius = 16),
                paddings = edgeInsets(start = 16, end = 16, top = 8, bottom = 8),
                background = listOf(
                    solidBackground().evaluate(
                        color = expression("@{secondary !: $SECONDARY}")
                    )
                ),
                action = action(
                    logId = "logout",
                    typed = actionDownload().evaluate(url = expression("logout")),
                ),
            ).evaluate(
                textColor = onSecondaryTextColor(),
            ),
        ),
    )
}

internal fun DivScope.themeSquare(theme: Theme): Div = container(
    width = fixedSize(40),
    height = fixedSize(40),
    border = border(
        cornerRadius = 8,
        stroke = stroke(width = 2.0).evaluate(
            color = expression(themeSelectionStrokeExpression(theme))
        ),
    ),
    background = listOf(solidBackground(color = divColor(theme.primary))),
    action = action(
        logId = "set_theme",
        url = divUrl(setThemeUrl(theme)),
    ),
)

/**
 * Default palette square — colors from [tk.vhhg.choredebt.div.DefaultColors], not from the DB.
 *
 * @return theme whose hex values match the DivKit `!:` fallbacks
 */
internal fun defaultTheme(): Theme = Theme(
    primary = unquote(PRIMARY),
    secondary = unquote(SECONDARY),
    onPrimary = unquote(ON_PRIMARY),
    onSecondary = unquote(ON_SECONDARY),
    error = unquote(ERROR),
    noError = unquote(NO_ERROR),
)

/**
 * Deep link that applies a palette on the client.
 *
 * Format: `choredebt://set-theme?primary=&secondary=&onPrimary=&onSecondary=&error=&noError=`.
 *
 * @param theme colors to encode
 *
 * @return URL for a DivKit action
 */
internal fun setThemeUrl(theme: Theme): String {
    fun enc(value: String) = URLEncoder.encode(value, StandardCharsets.UTF_8)
    return "choredebt://set-theme" +
        "?primary=${enc(theme.primary)}" +
        "&secondary=${enc(theme.secondary)}" +
        "&onPrimary=${enc(theme.onPrimary)}" +
        "&onSecondary=${enc(theme.onSecondary)}" +
        "&error=${enc(theme.error)}" +
        "&noError=${enc(theme.noError)}"
}

internal fun themeSelectionStrokeExpression(theme: Theme): String =
    "@{(primary !: $PRIMARY) == '${theme.primary}' " +
        "&& (secondary !: $SECONDARY) == '${theme.secondary}' " +
        "&& (onPrimary !: $ON_PRIMARY) == '${theme.onPrimary}' " +
        "&& (onSecondary !: $ON_SECONDARY) == '${theme.onSecondary}' " +
        "&& (error !: $ERROR) == '${theme.error}' " +
        "&& (noError !: $NO_ERROR) == '${theme.noError}' " +
        "? '${theme.secondary}' : '${theme.primary}'}"

private fun unquote(quoted: String): String = quoted.trim('\'')
