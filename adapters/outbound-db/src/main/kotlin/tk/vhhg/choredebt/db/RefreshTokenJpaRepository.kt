package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.transaction.annotation.Transactional
import tk.vhhg.choredebt.db.entity.RefreshTokenEntity

/**
 * Spring Data repository for [RefreshTokenEntity] (`refresh_tokens`).
 */
interface RefreshTokenJpaRepository : JpaRepository<RefreshTokenEntity, String> {
    /**
     * Token row whose stored digest matches.
     *
     * @param tokenHash SHA-256/Base64 digest of a refresh JWT.
     *
     * @return matching row, or `null`.
     */
    fun findByTokenHash(tokenHash: String): RefreshTokenEntity?

    /**
     * Delete the row for this digest.
     *
     * @param refreshToken SHA-256/Base64 digest (same value as `token_hash`).
     */
    @Modifying
    @Transactional
    fun deleteByTokenHash(refreshToken: String)
}
