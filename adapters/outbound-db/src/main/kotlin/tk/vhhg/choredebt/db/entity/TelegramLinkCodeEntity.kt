package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table

/**
 * JPA row on `telegram_link_codes`: one-time code that binds a Telegram
 * account to a [PersonEntity].
 *
 * `code` is the primary key. `expires_at` is Unix seconds.
 * There is no dedicated domain type; [tk.vhhg.choredebt.db.TelegramIdentityRepositoryImpl]
 * issues and consumes these rows.
 *
 */
@Entity
@Table(name = "telegram_link_codes")
class TelegramLinkCodeEntity(
    @Id
    @Column(name = "code")
    val code: String,

    @Column(name = "person_id", nullable = false)
    val personId: Int,

    @Column(name = "expires_at", nullable = false)
    val expiresAt: Long,
)
