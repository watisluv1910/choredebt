package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import tk.vhhg.choredebt.db.entity.TelegramLinkCodeEntity

/**
 * Spring Data repository for [TelegramLinkCodeEntity]
 * (`telegram_link_codes`).
 */
interface TelegramLinkCodeJpaRepository : JpaRepository<TelegramLinkCodeEntity, String> {
    /**
     * Link codes issued for a person.
     *
     * @param personId `telegram_link_codes.person_id`.
     *
     * @return all rows for that person.
     */
    fun findByPersonId(personId: Int): List<TelegramLinkCodeEntity>

    /**
     * Delete every link code for a person.
     *
     * @param personId person whose codes are removed.
     */
    fun deleteByPersonId(personId: Int)
}
