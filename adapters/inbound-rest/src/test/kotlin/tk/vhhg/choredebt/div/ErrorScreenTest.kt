package tk.vhhg.choredebt.div

import divkit.dsl.data
import divkit.dsl.divan
import tk.vhhg.choredebt.div.page.ErrorPage
import tools.jackson.databind.json.JsonMapper
import kotlin.test.Test

class ErrorScreenTest {

    @Test
    fun printErrorScreen() {
        divan {
            data(
                logId = "error_screen",
                div = ErrorPage()
            )
        }.json.also(::println)
    }
    private val Any.json get() = JsonMapper.builder().build().writeValueAsString(this)
}