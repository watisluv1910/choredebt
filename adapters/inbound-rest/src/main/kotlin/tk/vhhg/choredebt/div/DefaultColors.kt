package tk.vhhg.choredebt.div

/**
 * Canonical default theme. Values are single-quoted hex strings for DivKit DSL
 * interpolation into `!:` fallbacks (e.g. `@{primary !: $PRIMARY}`).
 *
 * This object is the sole definition of default-ness — it is not stored in the DB.
 */
object DefaultColors {
    const val PRIMARY = "'#8FBE8F'"
    const val SECONDARY = "'#B6D3A5'"
    const val ON_PRIMARY = "'#000000'"
    const val ON_SECONDARY = "'#000000'"
    const val ERROR = "'#CC3333'"
    const val NO_ERROR = "'#000000'"
}
