package tk.vhhg.choredebt

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.ApplicationContext
import org.springframework.orm.jpa.support.OpenEntityManagerInViewInterceptor
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie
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
            "/app/profile",
        ).forEach { path ->
            mockMvc.perform(get(path))
                .andExpect(status().is3xxRedirection)
                .andExpect(redirectedUrl("/"))
        }
    }

    @Test
    fun publicAuthPagesRender() {
        mockMvc.perform(get("/register")).andExpect(status().isOk)
        mockMvc.perform(get("/restore")).andExpect(status().isOk)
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
}
