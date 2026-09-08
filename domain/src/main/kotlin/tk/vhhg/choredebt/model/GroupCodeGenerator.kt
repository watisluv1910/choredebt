package tk.vhhg.choredebt.model

import kotlin.random.Random

/**
 * Generates unique household join codes from [GroupCodeAlphabet].
 *
 * Each code has [GroupCodeAlphabet.LENGTH] characters picked uniformly
 * from [GroupCodeAlphabet.CHARS]. Generation retries until the result is
 * absent from `exclude`, up to 100 attempts.
 *
 */
object GroupCodeGenerator {
    private const val MAX_ATTEMPTS = 100

    /**
     * Generate a join code that is not in `exclude`.
     *
     * @param exclude codes that must not be returned (already in use).
     * @param random  source of randomness.
     *
     * @return a new [GroupCodeAlphabet.LENGTH]-character code.
     *
     * @throws IllegalStateException if 100 attempts all collide with `exclude`.
     */
    fun generate(exclude: Set<String> = emptySet(), random: Random = Random.Default): String {
        repeat(MAX_ATTEMPTS) {
            val code = buildString {
                repeat(GroupCodeAlphabet.LENGTH) {
                    append(GroupCodeAlphabet.CHARS[random.nextInt(GroupCodeAlphabet.CHARS.length)])
                }
            }
            if (code !in exclude) return code
        }
        error("Failed to generate unique group code after $MAX_ATTEMPTS attempts")
    }
}
