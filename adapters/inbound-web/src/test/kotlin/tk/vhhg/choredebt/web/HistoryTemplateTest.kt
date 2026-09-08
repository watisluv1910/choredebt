package tk.vhhg.choredebt.web

import org.thymeleaf.TemplateEngine
import org.thymeleaf.context.Context
import org.thymeleaf.spring6.SpringTemplateEngine
import org.thymeleaf.templatemode.TemplateMode
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.HistoryPage
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse

class HistoryTemplateTest {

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
    fun rendersMultipleParticipantsInvalidRangeAndSeparateCancellationAction() {
        val members = listOf(person(1, "Алиса"), person(2, "Боб"))
        val filter = HistoryFilter.parse(
            author = null,
            participant = "1,2",
            from = "02.05.2024 17:30",
            to = "01.05.2024 17:30",
            expanded = true,
            now = ZonedDateTime.now(HistoryDateTime.ZONE),
        )

        val context = Context().apply {
            setVariable("csrfToken", "test")
            setVariable("filter", filter)
            setVariable("members", members)
            setVariable("participantSummary", "Алиса, Боб")
            setVariable("cancellable", null)
            setVariable("page", HistoryPage(emptyList(), null))
        }

        val html = engine.process("fragments/history", context)

        assertContains(html, "Кто добавил")
        assertContains(html, "Кто участвует")
        assertContains(html, "data-history-participant-picker")
        assertContains(html, "data-details-overlay")
        assertContains(html, "data-details-overlay-content")
        assertContains(html, "Алиса, Боб")
        assertContains(html, "Дата «с» не может быть позже даты «по»")
        assertContains(html, "aria-invalid=\"true\"")
        assertContains(html, "Отменить свою последнюю операцию")
        assertFalse(html.contains("Автор операции"))
        assertFalse(html.contains(">Участник<"))
    }

    private fun person(id: Int, name: String) = Person(
        id = PersonId(id),
        name = name,
        groupId = GroupId(1),
        dative = name,
        username = name.lowercase(),
    )
}
