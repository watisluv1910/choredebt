package tk.vhhg.choredebt.web

import org.thymeleaf.TemplateEngine
import org.thymeleaf.context.Context
import org.thymeleaf.spring6.SpringTemplateEngine
import org.thymeleaf.templatemode.TemplateMode
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver
import tk.vhhg.choredebt.model.Chore
import tk.vhhg.choredebt.model.ChoreEvent
import tk.vhhg.choredebt.model.ChoreEventId
import tk.vhhg.choredebt.model.ChoreId
import tk.vhhg.choredebt.model.ChoreSchedule
import tk.vhhg.choredebt.model.ChoreUrgency
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.OpenChoreItem
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonChoreStatus
import tk.vhhg.choredebt.model.PersonId
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertContains

class ChoresTemplateTest {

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
    fun rendersOpenChoreWithNumericEventId() {
        val bob = Person(PersonId(1), "Боб", GroupId(1), dative = "Бобу", username = "bob")
        val item = OpenChoreItem(
            event = ChoreEvent(
                id = ChoreEventId(42),
                choreId = ChoreId(7),
                groupId = GroupId(1),
                assignedPersonId = bob.id,
                assignedAt = Instant.parse("2026-01-05T20:00:00Z"),
            ),
            chore = Chore(
                id = ChoreId(7),
                groupId = GroupId(1),
                code = "dishes",
                name = "Посуда",
                schedule = ChoreSchedule.continuous(),
            ),
            assignedPerson = bob,
            urgency = ChoreUrgency.OVERDUE,
        )
        val context = Context().apply {
            setVariable("csrfToken", "test")
            setVariable("items", listOf(item))
            setVariable("people", listOf(PersonChoreStatus(bob, true)))
            setVariable("zone", ZoneId.of("Asia/Vladivostok"))
        }

        val html = engine.process("fragments/chores", context)

        assertContains(html, "name=\"eventIds\" value=\"42\"")
        assertContains(html, "#42")
        assertContains(html, "Посуда")
        assertContains(html, "overdue")
        assertContains(html, "06.01.2026")
    }
}
