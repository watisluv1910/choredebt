package tk.vhhg.choredebt.web

import org.thymeleaf.TemplateEngine
import org.thymeleaf.context.Context
import org.thymeleaf.spring6.SpringTemplateEngine
import org.thymeleaf.templatemode.TemplateMode
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import kotlin.test.Test
import kotlin.test.assertContains

class ChoreSettingsTemplateTest {
    private val engine: TemplateEngine = SpringTemplateEngine().apply {
        setTemplateResolver(
            ClassLoaderTemplateResolver().apply {
                prefix = "templates/"
                suffix = ".html"
                templateMode = TemplateMode.HTML
                characterEncoding = Charsets.UTF_8.name()
            },
        )
    }

    @Test
    fun rendersSelectedResponsibilityUsingLongChoreId() {
        val member = Person(
            id = PersonId(1),
            name = "Алиса",
            groupId = GroupId(1),
            dative = "Алисе",
            username = "alice",
        )
        val chore = Chore(
            id = ChoreId(42),
            groupId = GroupId(1),
            code = "dishes",
            name = "Посуда",
            schedule = ChoreSchedule.continuous(),
        )
        val context = Context().apply {
            setVariable("csrfToken", "test")
            setVariable("currentUser", WebUser(member.id, member.username))
            setVariable("nav", "/app/chores/settings")
            setVariable("chores", listOf(chore))
            setVariable("members", listOf(member))
            setVariable("responsibilities", mapOf(chore.id.value to setOf(member.id.value)))
        }

        val html = engine.process("chore-settings", context)

        assertContains(html, "value=\"1\"")
        assertContains(html, "checked=\"checked\"")
    }
}
