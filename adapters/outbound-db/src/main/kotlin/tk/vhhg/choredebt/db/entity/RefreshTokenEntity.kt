@file:Suppress("JpaDataSourceORMInspection")

package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.SequenceGenerator
import jakarta.persistence.Table

/**
 * JPA row on `refresh_tokens`: stored digest of a refresh JWT.
 *
 * `token_hash` is a SHA-256/Base64 digest, not the plaintext token.
 * There is no dedicated domain type; [tk.vhhg.choredebt.db.AuthRepositoryImpl]
 * owns the lifecycle.
 *
 */
@Entity
@Table(name = "refresh_tokens")
class RefreshTokenEntity(
    @Id
    @GeneratedValue(
        strategy = GenerationType.SEQUENCE,
        generator = "refresh_token_seq"

    )
    @SequenceGenerator(
        name = "refresh_token_seq",
        sequenceName = "refresh_token_id_seq",
        allocationSize = 1
    )
    val id: Int = 0,
    @Column(name = "token_hash", nullable = false)
    @Suppress("unused")
    val tokenHash: String,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "person_id", nullable = false)
    val person: PersonEntity,
)
