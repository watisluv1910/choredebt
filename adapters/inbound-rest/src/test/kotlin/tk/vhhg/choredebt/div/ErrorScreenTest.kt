package tk.vhhg.choredebt.div

import divkit.dsl.data
import divkit.dsl.divan
import tk.vhhg.choredebt.div.page.ErrorPage
import tk.vhhg.choredebt.log.AppMarkers
import tools.jackson.databind.json.JsonMapper
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlin.test.Test

class ErrorScreenTest {

    private val log = KotlinLogging.logger {}

    @Test
    fun printErrorScreen() {
        divan {
            data(
                logId = "error_screen",
                div = ErrorPage()
            )
        }.json.also { log.debug(AppMarkers.LIVE) { it } }
    }
    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)
}