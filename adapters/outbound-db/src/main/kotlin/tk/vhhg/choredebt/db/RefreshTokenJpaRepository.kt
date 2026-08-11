package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.RefreshTokenEntity

interface RefreshTokenJpaRepository : JpaRepository<RefreshTokenEntity, String> {
    fun findByTokenHash(tokenHash: String): RefreshTokenEntity?
    @Modifying
    @Transactional
    fun deleteByTokenHash(refreshToken: String)
}
