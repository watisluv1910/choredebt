package tk.vhhg.choredebt

import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.startsWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.ApplicationContext
import org.springframework.orm.jpa.support.OpenEntityManagerInViewInterceptor
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tk.vhhg.choredebt.testsupport.PostgresIntegrationTest
import kotlin.test.Test
import kotlin.test.assertTrue

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(
    properties = [
        "chore.legacy-punish-http=false",
        "web.secure-cookies=false",
    ]
)
class ApplicationSmokeTest(
    @Autowired val mockMvc: MockMvc,
    @Autowired val context: ApplicationContext,
) : PostgresIntegrationTest() {
    @Test
    fun rootShowsLoginAndIssuesCsrfCookie() {
        mockMvc.perform(get("/"))
            .andExpect(status().isOk)
            .andExpect(cookie().exists("XSRF-TOKEN"))
    }

    @Test
    fun eventStreamsDoNotKeepDatabaseSessionsOpen() {
        assertTrue(context.getBeanNamesForType(OpenEntityManagerInViewInterceptor::class.java).isEmpty())
    }

    @Test
    fun unauthenticatedAppRedirectsHome() {
        listOf(
            "/app/debts",
            "/app/history",
            "/app/chores",
            "/app/leaderboard",
            "/app/chores/settings",
            "/app/personal",
            "/app/profile",
        ).forEach { path ->
            mockMvc.perform(get(path))
                .andExpect(status().is3xxRedirection)
                .andExpect(redirectedUrl("/"))
        }
    }

    @Test
    fun loginAndRegistrationOpenKeycloak() {
        mapOf("/login" to "code_challenge_method=S256", "/register" to "prompt=create").forEach { (path, parameter) ->
            mockMvc.perform(get(path))
                .andExpect(status().is3xxRedirection)
                .andExpect(header().string("Location", startsWith("$KEYCLOAK/protocol/openid-connect/auth?")))
                .andExpect(header().string("Location", containsString(parameter)))
                .andExpect(cookie().httpOnly("LOGIN_STATE", true))
        }
    }

    @Test
    fun callbackWithoutStartedLoginIsRejected() {
        mockMvc.perform(get("/login/callback").param("code", "stolen").param("state", "guess"))
            .andExpect(redirectedUrl("/?error=expired"))
            .andExpect(cookie().doesNotExist("ACCESS_TOKEN"))
    }

    @Test
    fun unknownInvitationRenders() {
        mockMvc.perform(get("/invite/unknown"))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("Приглашение больше не действует")))
    }

    @Test
    fun installedAppFilesArePublicAndRevalidated() {
        mapOf(
            "/sw.js" to "text/javascript",
            "/manifest.json" to "application/json",
            "/offline.html" to "text/html",
            "/icons/icon-192.png" to "image/png",
            "/css/app.css" to "text/css",
        ).forEach { (path, type) ->
            mockMvc.perform(get(path))
                .andExpect(status().isOk)
                .andExpect(content().contentTypeCompatibleWith(type))
                .andExpect(header().string("Cache-Control", "no-cache"))
        }
    }

    @Test
    fun divAuthContractStaysOnDivPrefix() {
        mockMvc.perform(get("/div/auth").header("X-App-Version", "1"))
            .andExpect(status().isOk)
    }

    @Test
    fun authLoginWithoutBodyIsRejected() {
        mockMvc.perform(post("/auth/login"))
            .andExpect(status().is4xxClientError)
    }

    private companion object {
        const val KEYCLOAK = "http://localhost:8180/realms/choredebt"
    }
}
