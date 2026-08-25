package tk.vhhg.choredebt.db

import org.springframework.stereotype.Repository
import tk.vhhg.choredebt.db.entity.toTheme
import tk.vhhg.choredebt.model.Theme
import tk.vhhg.choredebt.port.ThemeRepository

@Repository
class ThemeRepositoryImpl(
    private val themeJpaRepository: ThemeJpaRepository,
) : ThemeRepository {
    override fun findAll(): List<Theme> =
        themeJpaRepository.findAll().map { it.toTheme() }
}
