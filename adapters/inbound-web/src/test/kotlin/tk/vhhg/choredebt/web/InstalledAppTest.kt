package tk.vhhg.choredebt.web

import org.thymeleaf.context.Context
import org.thymeleaf.spring6.SpringTemplateEngine
import org.thymeleaf.templatemode.TemplateMode
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver
import tk.vhhg.choredebt.model.PersonId
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class InstalledAppTest {

    /** One missing file would keep the browser from installing the service worker. */
    @Test
    fun serviceWorkerNamesExistingFiles() {
        val worker = static("sw.js")
        val saved = worker.substringAfter("OFFLINE_FILES = [").substringBefore("];")
        val files = paths(saved) + "/offline.html" + paths(worker.substringAfter("showNotification"))
        assertTrue(files.size > 5, files.toString())
        files.forEach { assertNotNull(resource(it), it) }
    }

    @Test
    fun manifestNamesExistingIcons() {
        val icons = paths(static("manifest.json")).filter { it.startsWith("/icons/") }
        assertTrue(icons.size >= 3, icons.toString())
        icons.forEach { assertNotNull(resource(it), it) }
    }

    @Test
    fun onlySignedInPagesCarryTheServerKey() {
        assertContains(head(WebUser(PersonId(1), "ann")), "<meta name=\"push-key\" content=\"server-key\">")
        assertFalse("push-key" in head(null))
        assertContains(head(null), "/manifest.json")
    }

    private fun head(user: WebUser?): String {
        val engine = SpringTemplateEngine().apply {
            setTemplateResolver(
                ClassLoaderTemplateResolver().apply {
                    prefix = "templates/"
                    suffix = ".html"
                    templateMode = TemplateMode.HTML
                    characterEncoding = Charsets.UTF_8.name()
                },
            )
        }
        val context = Context().apply {
            setVariable("csrfToken", "test")
            setVariable("currentUser", user)
            setVariable("pushKey", "server-key")
        }
        return engine.process("fragments/shell", setOf("head"), context)
    }

    private fun paths(text: String): List<String> =
        Regex("\"(/[^\"]+)\"").findAll(text).map { it.groupValues[1] }.toList()

    private fun static(name: String): String = assertNotNull(resource("/$name")).readText()

    private fun resource(path: String) = javaClass.getResource("/static$path")
}
