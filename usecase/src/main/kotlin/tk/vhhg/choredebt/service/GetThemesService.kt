package tk.vhhg.choredebt.service

import org.springframework.stereotype.Service
import tk.vhhg.choredebt.model.Theme
import tk.vhhg.choredebt.port.ThemeRepository

@Service
class GetThemesService(
    private val themeRepo: ThemeRepository,
) {
    operator fun invoke(): List<Theme> = themeRepo.findAll()
}
