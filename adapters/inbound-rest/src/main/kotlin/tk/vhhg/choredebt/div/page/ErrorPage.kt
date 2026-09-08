package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.Res
import tk.vhhg.choredebt.div.divUrl
import tk.vhhg.choredebt.div.onPrimaryTextColor
import tk.vhhg.choredebt.div.template.wideButton

/**
 * Fallback card when the DivKit client cannot load a screen.
 *
 * Retry uses `choredebt://retry`.
 *
 * @return centered error column
 */
fun DivScope.ErrorPage() = column(
    itemSpacing = 16,
    height = matchParentSize(),
    contentAlignmentHorizontal = center,
    contentAlignmentVertical = center,
    items = listOf(
        text(
            text = Res.error.ru,
            fontSize = 36,
            fontWeight = bold,
            textAlignmentHorizontal = center,
        ).evaluate(
            textColor = onPrimaryTextColor(),
        ),
        text(
            text = Res.try_later_or_update.ru,
            fontSize = 18,
            textAlignmentHorizontal = center,
        ).evaluate(
            textColor = onPrimaryTextColor(),
        ),
        wideButton(
            text = Res.retry.ru,
            action = action(
                logId = "retry_on_error",
                url = divUrl("choredebt://retry")
            )
        ) + textProps(
            width = wrapContentSize(),
            paddings = edgeInsets(all = 16)
        )
    )
)
