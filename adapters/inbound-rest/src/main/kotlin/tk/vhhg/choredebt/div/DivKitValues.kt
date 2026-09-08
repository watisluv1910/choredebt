package tk.vhhg.choredebt.div

import divkit.dsl.Color
import divkit.dsl.Url

/**
 * DivKit color without the deprecated `DivScope` receiver.
 *
 * @param argb hex color such as `#FFFFFFFF`
 *
 * @return DivKit [Color]
 */
fun divColor(argb: String): Color = divkit.dsl.color(argb)

/**
 * DivKit URL without the deprecated `DivScope` receiver.
 *
 * @param value action or asset URL
 *
 * @return DivKit [Url]
 */
fun divUrl(value: String): Url = divkit.dsl.url(value)
