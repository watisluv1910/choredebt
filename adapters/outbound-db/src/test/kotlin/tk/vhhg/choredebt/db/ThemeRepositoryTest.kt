package tk.vhhg.choredebt.db

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.annotation.Import
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.test.context.TestPropertySource
import tk.vhhg.choredebt.db.entity.ThemeEntity
import tk.vhhg.choredebt.model.Theme
import tk.vhhg.choredebt.port.ThemeRepository
import kotlin.test.Test
import kotlin.test.assertEquals

@DataJpaTest
@EntityScan
@EnableJpaRepositories
@TestPropertySource(properties = ["spring.flyway.enabled=false"])
@Import(ThemeRepositoryImpl::class)
class ThemeRepositoryTest(
    @Autowired val themeRepo: ThemeRepository,
    @Autowired val themeJpaRepository: ThemeJpaRepository,
) {

    @Test
    fun findAllReturnsSeededPaletteColors() {
        val seeds = listOf(
            Theme("#5B9BD5", "#A4C8E8", "#FFFFFF", "#1A1A1A", "#D64545", "#2E7D32"),
            Theme("#E8927C", "#F5C4B8", "#1A1A1A", "#1A1A1A", "#B71C1C", "#1A1A1A"),
            Theme("#9B8EC4", "#C9BFE0", "#FFFFFF", "#2D2640", "#C62828", "#2D2640"),
            Theme("#607D8B", "#90A4AE", "#FFFFFF", "#263238", "#EF5350", "#263238"),
        )
        seeds.forEach { theme ->
            themeJpaRepository.save(
                ThemeEntity(
                    primaryColor = theme.primary,
                    secondaryColor = theme.secondary,
                    onPrimary = theme.onPrimary,
                    onSecondary = theme.onSecondary,
                    errorColor = theme.error,
                    noError = theme.noError,
                )
            )
        }

        val found = themeRepo.findAll()
        assertEquals(4, found.size)
        assertEquals(seeds, found)
    }
}
