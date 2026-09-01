package tk.vhhg.choredebt.div

import divkit.dsl.Color
import divkit.dsl.core.ExpressionProperty
import divkit.dsl.core.expression

fun onPrimaryTextColor(): ExpressionProperty<Color> =
    expression("@{onPrimary !: ${DefaultColors.ON_PRIMARY}}")

fun onSecondaryTextColor(): ExpressionProperty<Color> =
    expression("@{onSecondary !: ${DefaultColors.ON_SECONDARY}}")
