package tk.vhhg.choredebt.div

import divkit.dsl.Color
import divkit.dsl.core.ExpressionProperty
import divkit.dsl.core.expression

/**
 * Text color expression `@{onPrimary !: ...}` with [DefaultColors.ON_PRIMARY] fallback.
 *
 * @return DivKit color expression
 */
fun onPrimaryTextColor(): ExpressionProperty<Color> =
    expression("@{onPrimary !: ${DefaultColors.ON_PRIMARY}}")

/**
 * Text color expression `@{onSecondary !: ...}` with [DefaultColors.ON_SECONDARY] fallback.
 *
 * @return DivKit color expression
 */
fun onSecondaryTextColor(): ExpressionProperty<Color> =
    expression("@{onSecondary !: ${DefaultColors.ON_SECONDARY}}")
