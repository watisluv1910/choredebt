package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import tk.vhhg.choredebt.db.entity.PushSubscriptionEntity

/**
 * Spring Data repository for [PushSubscriptionEntity] (`push_subscriptions`).
 */
interface PushSubscriptionJpaRepository : JpaRepository<PushSubscriptionEntity, String> {
    /**
     * Devices of several people.
     *
     * @param personIds owners.
     *
     * @return rows in no particular order.
     */
    fun findByPersonIdIn(personIds: Collection<Int>): List<PushSubscriptionEntity>

    /**
     * Insert the device or hand it over to another owner.
     *
     * @param endpoint  primary key.
     * @param personId  owner.
     * @param publicKey `p256dh` key of the browser.
     * @param secret    `auth` secret of the browser.
     *
     * @return number of rows written.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        value = """
            INSERT INTO push_subscriptions (endpoint, person_id, public_key, secret)
            VALUES (:endpoint, :personId, :publicKey, :secret)
            ON CONFLICT (endpoint) DO UPDATE
            SET person_id = excluded.person_id, public_key = excluded.public_key, secret = excluded.secret
            """,
        nativeQuery = true,
    )
    fun replace(
        @Param("endpoint") endpoint: String,
        @Param("personId") personId: Int,
        @Param("publicKey") publicKey: String,
        @Param("secret") secret: String,
    ): Int

    /**
     * Delete one device.
     *
     * @param endpoint primary key.
     *
     * @return number of rows deleted.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM PushSubscriptionEntity s WHERE s.endpoint = :endpoint")
    fun removeByEndpoint(@Param("endpoint") endpoint: String): Int
}
