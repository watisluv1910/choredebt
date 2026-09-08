package tk.vhhg.choredebt.model

/**
 * Represents a UI color palette.
 *
 * Values are CSS hex color strings (for example `#5B9BD5`):
 *
 * - `primary` / `secondary` – surface colors.
 * - `onPrimary` / `onSecondary` – contrasting content on those surfaces.
 * - `error` – error / negative accent.
 * - `noError` – success / non-error accent.
 *
 */
data class Theme(
    val primary: String,
    val secondary: String,
    val onPrimary: String,
    val onSecondary: String,
    val error: String,
    val noError: String,
)
