package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import tk.vhhg.choredebt.db.entity.ThemeEntity

interface ThemeJpaRepository : JpaRepository<ThemeEntity, Int>
