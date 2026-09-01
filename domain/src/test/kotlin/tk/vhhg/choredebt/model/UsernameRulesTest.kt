package tk.vhhg.choredebt.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UsernameRulesTest {

    @Test
    fun acceptsValidUsernames() {
        listOf(
            "a",
            "Alice",
            "user_name",
            "user.name",
            "user-name",
            "a.b_c-1",
            "Z9",
        ).forEach { username ->
            assertTrue(UsernameRules.isValid(username), "expected valid: $username")
        }
    }

    @Test
    fun rejectsInvalidUsernames() {
        listOf(
            "",
            "-user",
            "user@name",
            "user name",
            "пользователь",
            "user!",
        ).forEach { username ->
            assertFalse(UsernameRules.isValid(username), "expected invalid: $username")
        }
    }
}
