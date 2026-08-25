package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.Theme

interface ThemeRepository {
    fun findAll(): List<Theme>
}
