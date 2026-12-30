package tk.vhhg.choredebt.model

/**
 * Defines the alphabet used to mint Telegram link codes.
 *
 * Codes are [LENGTH] characters drawn from [CHARS]: uppercase
 * English letters with `I` and `O` omitted so they are not confused
 * with digits.
 *
 */
object LinkCodeAlphabet {
    /** Characters a generated link code may contain. */
    const val CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    /** Length of a generated link code. */
    const val LENGTH = 6
}
