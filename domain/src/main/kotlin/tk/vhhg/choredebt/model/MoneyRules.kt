package tk.vhhg.choredebt.model

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.absoluteValue

/**
 * Defines how typed amounts become integer cents and how cents are printed.
 *
 * Every adapter goes through [parse] and [format], so the browser, DivKit, and
 * Telegram accept and show the same strings. Amounts are limited to
 * [MAX_CENTS] in either direction: group balances are summed in SQL and have to
 * stay within a `long`.
 *
 */
object MoneyRules {
    /** Scale from display units to stored integer cents. */
    const val CENTS_IN_UNIT = 100
    /** Largest accepted absolute amount in cents (one billion units). */
    const val MAX_CENTS = 100_000_000_000L
    private val PART_PATTERN = Regex("""^-?(?:\d{1,18}(?:\.\d{0,18})?|\.\d{1,18})$""")

    /**
     * Parse a money string into integer cents.
     *
     * Splits on `+` and sums the parts. Commas are treated as decimal
     * separators and spaces between digits are ignored (`1 000,50`). Each part
     * is rounded half-up to two fraction digits. Exponents are not accepted.
     *
     * @param value raw user input such as `12,34` or `100+50`.
     *
     * @return amount in cents, or `null` if any part is not a plain number or
     *         the sum exceeds [MAX_CENTS].
     */
    fun parse(value: String): Long? {
        val parts = value.filterNot(Char::isWhitespace).replace(',', '.').split('+')
        if (parts.any { !PART_PATTERN.matches(it) }) return null
        val cents = parts
            .sumOf { BigDecimal(it).setScale(2, RoundingMode.HALF_UP) }
            .multiply(BigDecimal(CENTS_IN_UNIT))
        if (cents.abs() > BigDecimal(MAX_CENTS)) return null
        return cents.longValueExact()
    }

    /**
     * Format cents as `d,dd` using the absolute value.
     *
     * There is no currency symbol and no sign.
     *
     * @param cents amount in cents; negative values are shown without a minus.
     *
     * @return formatted money string such as `12,05`.
     */
    fun format(cents: Long): String =
        "%d,%02d".format(cents.absoluteValue / CENTS_IN_UNIT, cents.absoluteValue % CENTS_IN_UNIT)

    /**
     * Format cents the way a number field expects them: `d.dd`, no exponent.
     *
     * @param cents amount in cents; negative values are shown without a minus.
     *
     * @return plain decimal string such as `12.05`.
     */
    fun formatInput(cents: Long): String =
        BigDecimal.valueOf(cents.absoluteValue, 2).toPlainString()
}
