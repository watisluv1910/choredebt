package tk.vhhg.choredebt.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoneyRulesTest {

    @Test
    fun parsesDecimalsSumsAndSigns() {
        assertEquals(1234L, MoneyRules.parse("12,34"))
        assertEquals(1234L, MoneyRules.parse("12.34"))
        assertEquals(300L, MoneyRules.parse("1+2"))
        assertEquals(-20200L, MoneyRules.parse("-202"))
        assertEquals(50L, MoneyRules.parse(".5"))
        assertEquals(500L, MoneyRules.parse("5."))
        assertEquals(1L, MoneyRules.parse("0,005"))
    }

    @Test
    fun ignoresSpacesBetweenDigits() {
        assertEquals(100_050L, MoneyRules.parse("1 000,50"))
        assertEquals(100_000L, MoneyRules.parse("1\u00A0000"))
    }

    @Test
    fun rejectsWhatIsNotAPlainNumber() {
        listOf("", " ", "nope", "+5", "5+", "1,2,3", "1e9", "1E+999999999", "--5", "0x10").forEach { value ->
            assertNull(MoneyRules.parse(value), "expected rejection: $value")
        }
    }

    @Test
    fun rejectsAmountsThatCouldOverflowBalances() {
        assertEquals(MoneyRules.MAX_CENTS, MoneyRules.parse("1000000000"))
        assertNull(MoneyRules.parse("1000000000,01"))
        assertNull(MoneyRules.parse("-1000000000,01"))
        assertNull(MoneyRules.parse("999999999999999999"))
        assertNull(MoneyRules.parse(List(50) { "90000000000000000" }.joinToString("+")))
    }

    @Test
    fun formatsWithoutSignOrExponent() {
        assertEquals("12,05", MoneyRules.format(-1205L))
        assertEquals("12345678,90", MoneyRules.format(1_234_567_890L))
        assertEquals("12345678.90", MoneyRules.formatInput(1_234_567_890L))
        assertEquals("0.05", MoneyRules.formatInput(-5L))
    }
}
