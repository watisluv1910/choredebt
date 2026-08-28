package tk.vhhg.choredebt.model

import kotlin.random.Random

object GroupCodeGenerator {
    private const val MAX_ATTEMPTS = 100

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
