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
import java.time.DayOfWeek
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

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
    fun rendersSelectedAndEmptyResponsibilitySets() {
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
            setVariable("sort", "created-desc")
            setVariable("sortExpanded", false)
        }

        val selectedHtml = engine.process("chore-settings", context)

        assertContains(selectedHtml, "value=\"1\"")
        assertContains(selectedHtml, "checked=\"checked\"")
        assertContains(selectedHtml, "<details class=\"settings-disclosure\">")
        assertContains(selectedHtml, "class=\"settings-disclosure chore-settings-disclosure\"")
        assertContains(selectedHtml, "Ответственных: от большего к меньшему")
        assertContains(selectedHtml, ">Удалить</button>")
        assertContains(selectedHtml, "src=\"/js/details.js\"")
        assertFalse(selectedHtml.contains("Посуда (dishes)"))
        assertFalse(selectedHtml.contains("Расписание, ответственные и параметры дела"))

        context.setVariable("responsibilities", mapOf(chore.id.value to emptySet<Int>()))
        val emptyHtml = engine.process("chore-settings", context)

        assertContains(emptyHtml, "value=\"1\"")
        assertFalse(emptyHtml.contains("checked=\"checked\""))
    }

    @Test
    fun sortsChoresByIdTypeAndActiveResponsibilityCount() {
        val oldest = chore(1, ChoreSchedule.interval(Duration.ofDays(1)))
        val middle = chore(
            2,
            ChoreSchedule.weekdayAligned(Duration.ofDays(7), DayOfWeek.MONDAY),
        )
        val newest = chore(3, ChoreSchedule.continuous())
        val chores = listOf(middle, oldest, newest)
        val responsibilities = mapOf(
            oldest.id.value to setOf(1, 2),
            middle.id.value to emptySet(),
            newest.id.value to setOf(1),
        )

        fun sortedIds(sort: ChoreSettingsSort) =
            sortChoresForSettings(chores, responsibilities, sort).map { it.id.value }

        assertEquals(listOf(3L, 2L, 1L), sortedIds(ChoreSettingsSort.CREATED_DESC))
        assertEquals(listOf(1L, 2L, 3L), sortedIds(ChoreSettingsSort.CREATED_ASC))
        assertEquals(listOf(1L, 2L, 3L), sortedIds(ChoreSettingsSort.TYPE))
        assertEquals(listOf(1L, 3L, 2L), sortedIds(ChoreSettingsSort.RESPONSIBLE_DESC))
        assertEquals(listOf(2L, 3L, 1L), sortedIds(ChoreSettingsSort.RESPONSIBLE_ASC))
        assertEquals(ChoreSettingsSort.CREATED_DESC, ChoreSettingsSort.parse("unsupported"))
    }

    private fun chore(id: Long, schedule: ChoreSchedule) = Chore(
        id = ChoreId(id),
        groupId = GroupId(1),
        code = "chore-$id",
        name = "Дело $id",
        schedule = schedule,
    )
}
