package tk.vhhg.choredebt.model

/**
 * Defines the alphabet used to mint household join codes.
 *
 * Codes are [LENGTH] characters drawn from [CHARS]: uppercase
 * English letters with `I` and `O` omitted so they are not confused
 * with digits.
 *
 */
object GroupCodeAlphabet {
    /** Characters a generated group code may contain. */
    const val CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    /** Length of a generated group code. */
    const val LENGTH = 5
}
