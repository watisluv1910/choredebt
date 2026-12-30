package tk.vhhg.choredebt.db

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import tk.vhhg.choredebt.db.entity.PersonEntity

/**
 * Spring Data repository for [PersonEntity] (`persons`).
 */
interface PersonJpaRepository : JpaRepository<PersonEntity, Int> {
    /**
     * Members of a group ordered by primary key.
     *
     * @param groupId `persons.group_id`.
     *
     * @return people in that group, `id` ascending.
     */
    @Query("SELECT p FROM PersonEntity p WHERE p.groupId = :groupId ORDER BY p.id ASC")
    fun findByGroupIdOrderByIdAsc(groupId: Int): List<PersonEntity>

    /**
     * Person with this login name, ignoring case.
     *
     * @param username `persons.username`.
     *
     * @return matching row, or `null`.
     */
    fun findFirstByUsernameIgnoreCaseOrderByIdAsc(username: String): PersonEntity?

    /**
     * Whether anybody has this login name, ignoring case.
     *
     * @param username `persons.username`.
     *
     * @return `true` when at least one row matches.
     */
    fun existsByUsernameIgnoreCase(username: String): Boolean

    /**
     * Person linked to an account of the identity provider.
     *
     * @param identitySubject `persons.identity_subject`.
     *
     * @return matching row, or `null`.
     */
    fun findByIdentitySubject(identitySubject: String): PersonEntity?

    /**
     * Next unused group id from `group_id_seq`.
     *
     * @return the next sequence value.
     */
    @Query(value = "SELECT nextval('group_id_seq')", nativeQuery = true)
    fun findNextGroupId(): Long

    /**
     * Person linked to a Telegram user id.
     *
     * @param telegramUserId `persons.telegram_user_id`.
     *
     * @return matching row, or `null`.
     */
    fun findByTelegramUserId(telegramUserId: Long): PersonEntity?

    /**
     * Person whose stored Telegram username matches, ignoring case.
     *
     * The column is not unique: a username may move to another account. The
     * most recently created person wins.
     *
     * @param telegramUsername `persons.telegram_username`.
     *
     * @return matching row, or `null`.
     */
    fun findFirstByTelegramUsernameIgnoreCaseOrderByIdDesc(telegramUsername: String): PersonEntity?
}
