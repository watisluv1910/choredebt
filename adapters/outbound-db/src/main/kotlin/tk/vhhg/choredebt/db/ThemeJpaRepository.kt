package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import tk.vhhg.choredebt.db.entity.ThemeEntity

/**
 * Spring Data repository for [ThemeEntity] (`themes`).
 */
interface ThemeJpaRepository : JpaRepository<ThemeEntity, Int>
