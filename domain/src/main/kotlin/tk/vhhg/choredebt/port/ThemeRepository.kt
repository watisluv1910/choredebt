package tk.vhhg.choredebt.port

import tk.vhhg.choredebt.model.Theme

/**
 * Persistence port for UI color themes.
 *
 * Application services use this contract to list available [Theme]s;
 * adapters implement it against storage.
 *
 */
interface ThemeRepository {
    /**
     * List every stored theme.
     *
     * @return all [Theme]s.
     */
    fun findAll(): List<Theme>
}
