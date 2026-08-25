package tk.vhhg.choredebt.service

import tk.vhhg.choredebt.model.Theme
import tk.vhhg.choredebt.port.ThemeRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class GetThemesServiceTest {

    @Test
    fun invokeReturnsThemesFromRepository() {
        val themes = listOf(
            Theme("#5B9BD5", "#A4C8E8", "#FFFFFF", "#1A1A1A", "#D64545", "#2E7D32"),
            Theme("#E8927C", "#F5C4B8", "#1A1A1A", "#1A1A1A", "#B71C1C", "#1A1A1A"),
        )
        val repo = object : ThemeRepository {
            override fun findAll(): List<Theme> = themes
        }
        val service = GetThemesService(repo)

        val result = service()

        assertEquals(2, result.size)
        assertSame(themes, result)
    }

    @Test
    fun invokeReturnsEmptyWhenRepositoryEmpty() {
        val repo = object : ThemeRepository {
            override fun findAll(): List<Theme> = emptyList()
        }

        assertEquals(emptyList(), GetThemesService(repo)())
    }
}
