package tk.vhhg.choredebt.model

/**
 * Defines grammatical gender used in Russian copy.
 *
 * `bool` is the nullable Boolean stored in persistence:
 *
 * - `true` – [MALE][MALE].
 * - `false` – [FEMALE][FEMALE].
 * - `null` – [UNKNOWN][UNKNOWN].
 *
 */
enum class Gender(val bool: Boolean?) {
    /** Male; persisted as `true`. */
    MALE(true),
    /** Female; persisted as `false`. */
    FEMALE(false),
    /** Unspecified; persisted as `null`. */
    UNKNOWN(null)
}

/**
 * Map a nullable Boolean to [Gender].
 *
 * Inverse of [Gender.bool]: `true` → [MALE][Gender.MALE],
 * `false` → [FEMALE][Gender.FEMALE], `null` →
 * [UNKNOWN][Gender.UNKNOWN].
 *
 * @receiver Boolean column value, or `null` when unknown.
 *
 * @return matching [Gender] constant.
 */
fun Boolean?.toGender() = when (this) {
    true -> Gender.MALE
    false -> Gender.FEMALE
    null -> Gender.UNKNOWN
}
