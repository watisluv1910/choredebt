package tk.vhhg.choredebt.service

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import tk.vhhg.choredebt.log.AppMarkers
import tk.vhhg.choredebt.model.Theme
import tk.vhhg.choredebt.port.ThemeRepository

/**
 * Application service that lists available UI themes.
 */
@Service
class GetThemesService(
    private val themeRepo: ThemeRepository,
) {

    private val log = KotlinLogging.logger {}

    /**
     * Load every persisted [Theme].
     *
     * @return all themes from [ThemeRepository.findAll].
     */
    operator fun invoke(): List<Theme> {
        val themes = themeRepo.findAll()
        log.debug(AppMarkers.LIVE) { "themes count=${themes.size}" }
        return themes
    }
}
