package tk.vhhg.choredebt.web

import org.thymeleaf.TemplateEngine
import org.thymeleaf.context.Context
import org.thymeleaf.spring6.SpringTemplateEngine
import org.thymeleaf.templatemode.TemplateMode
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver
import tk.vhhg.choredebt.model.Balance
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class DebtsTemplateTest {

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
    fun rejectedOperationKeepsTypedValues() {
        val alice = Person(PersonId(1), "Алиса", GroupId(1), dative = "Алисе", username = "alice")
        val bob = Person(PersonId(2), "Боб", GroupId(1), dative = "Бобу", username = "bob")
        val context = Context().apply {
            setVariable("csrfToken", "test")
            setVariable("balances", listOf(Balance(alice, bob, 1000L)))
            setVariable("members", listOf(alice, bob))
            setVariable("form", DebtForm("12,3,4", "пицца", setOf(2)))
            setVariable("debtError", "Некорректная сумма")
        }

        val html = engine.process("fragments/debts", context)

        assertContains(html, "Боб должен Алисе 10,00")
        assertContains(html, "Некорректная сумма")
        assertContains(html, "value=\"12,3,4\"")
        assertContains(html, "value=\"пицца\"")
        assertEquals(1, Regex("checked=\"checked\"").findAll(html).count())
        assertContains(html, "id=\"debts-balances\" data-live=\"debts\"")
    }
}
