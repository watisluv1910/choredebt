package tk.vhhg.choredebt.service

import org.springframework.stereotype.Service
import tk.vhhg.choredebt.model.Theme
import tk.vhhg.choredebt.port.ThemeRepository

/**
 * Application service that lists available UI themes.
 */
@Service
class GetThemesService(
    private val themeRepo: ThemeRepository,
) {
    /**
     * Load every persisted [Theme].
     *
     * @return all themes from [ThemeRepository.findAll].
     */
    operator fun invoke(): List<Theme> = themeRepo.findAll()
}
