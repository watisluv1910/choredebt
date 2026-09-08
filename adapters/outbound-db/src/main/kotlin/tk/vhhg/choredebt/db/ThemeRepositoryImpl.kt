package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.db.entity.toTheme
import tk.vhhg.choredebt.model.Theme
import tk.vhhg.choredebt.port.ThemeRepository

/**
 * JPA implementation of [ThemeRepository].
 *
 * Maps `themes` rows to [Theme].
 *
 */
@Repository
class ThemeRepositoryImpl(
    private val themeJpaRepository: ThemeJpaRepository,
) : ThemeRepository {
    /**
     * All stored color palettes.
     *
     * @return every [Theme] mapped from [tk.vhhg.choredebt.db.entity.ThemeEntity].
     */
    override fun findAll(): List<Theme> =
        themeJpaRepository.findAll().map { it.toTheme() }
}
