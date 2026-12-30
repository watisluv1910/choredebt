package tk.vhhg.choredebt.div

import divkit.dsl.Div
import divkit.dsl.data
import divkit.dsl.divan
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.page.ProfilePage
import tk.vhhg.choredebt.div.page.defaultTheme
import tk.vhhg.choredebt.div.page.setThemeUrl
import tk.vhhg.choredebt.model.Theme
import tools.jackson.databind.json.JsonMapper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfilePageTest {

    private val dbThemes = listOf(
        Theme("#5B9BD5", "#A4C8E8", "#FFFFFF", "#1A1A1A", "#D64545", "#2E7D32"),
        Theme("#E8927C", "#F5C4B8", "#1A1A1A", "#1A1A1A", "#B71C1C", "#1A1A1A"),
        Theme("#9B8EC4", "#C9BFE0", "#FFFFFF", "#2D2640", "#C62828", "#2D2640"),
        Theme("#607D8B", "#90A4AE", "#FFFFFF", "#263238", "#EF5350", "#263238"),
    )

    private fun card(div: DivScope.() -> Div) = divan {
        data(logId = "scaffold", div = div())
    }

    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)

    private fun profileJson(
        username: String = "alice",
        invitationUrl: String = "https://home.example.com/invite/token",
        themes: List<Theme> = dbThemes,
    ) = card { ProfilePage(username, invitationUrl, themes) }.json

    @Test
    fun hasFiveSetThemeActions() {
        val json = profileJson()
        assertEquals(5, Regex("""choredebt://set-theme\?""").findAll(json).count(), json)
    }

    @Test
    fun firstSquareUsesDefaultPrimaryFill() {
        val json = profileJson()
        val defaultPrimary = defaultTheme().primary.removePrefix("#")
        assertTrue(
            json.contains(defaultPrimary, ignoreCase = true),
            "missing default primary fill $defaultPrimary in $json",
        )
    }

    @Test
    fun eachSetThemeUrlHasAllSixColorParams() {
        val allPalettes = listOf(defaultTheme()) + dbThemes
        for (theme in allPalettes) {
            val url = setThemeUrl(theme)
            assertTrue(url.contains("primary="), url)
            assertTrue(url.contains("secondary="), url)
            assertTrue(url.contains("onPrimary="), url)
            assertTrue(url.contains("onSecondary="), url)
            assertTrue(url.contains("error="), url)
            assertTrue(url.contains("noError="), url)
            assertTrue(profileJson().contains(url), "missing baked URL $url")
        }
    }

    @Test
    fun invitationLinkIsShownAndCopied() {
        val json = profileJson()
        assertEquals(2, Regex("https://home.example.com/invite/token").findAll(json).count(), json)
        assertTrue(json.contains("copy_invitation"), json)
    }

    @Test
    fun hasLogoutAction() {
        val json = profileJson()
        assertTrue(json.contains("\"type\":\"download\"") || json.contains("\"type\": \"download\""), json)
        assertTrue(json.contains("logout"), json)
        assertFalse(json.contains("choredebt://drop-tokens"), json)
    }

    @Test
    fun selectionExpressionUsesFallbackForAllSixChannels() {
        val json = profileJson()
        assertTrue(json.contains("(primary !:"), json)
        assertTrue(json.contains("(secondary !:"), json)
        assertTrue(json.contains("(onPrimary !:"), json)
        assertTrue(json.contains("(onSecondary !:"), json)
        assertTrue(json.contains("(error !:"), json)
        assertTrue(json.contains("(noError !:"), json)
    }
}
