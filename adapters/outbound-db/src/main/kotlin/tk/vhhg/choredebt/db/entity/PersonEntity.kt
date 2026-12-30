@file:Suppress("JpaDataSourceORMInspection")

package tk.vhhg.choredebt.db.entity

import jakarta.persistence.*
import org.hibernate.annotations.DynamicUpdate
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.toGender

/**
 * JPA mapping of [Person] onto the `persons` table.
 *
 * One household member: display name, dative form, login `username`,
 * account id at the identity provider, group membership, optional gender flag,
 * and optional Telegram identity. `chores_active` stores the person's assignment
 * participation preference. `toPerson()` does not copy account or
 * Telegram fields onto the domain type. The legacy `pwd_hash` column is not
 * mapped; it only feeds the one-time migration to the provider.
 *
 * Only changed columns are written: the profile, the group, and the Telegram
 * link of one person may change at the same moment.
 *
 */
@Entity
@DynamicUpdate
@Table(name = "persons")
class PersonEntity(

    @Id
    @GeneratedValue(
        strategy = GenerationType.SEQUENCE,
        generator = "persons_seq"
    )
    @SequenceGenerator(
        name = "persons_seq",
        sequenceName = "persons_id_seq",
        allocationSize = 1
    )
    val id: Int = 0,

    @Column(name = "name", nullable = false)
    var name: String,

    @Column(name = "dative", nullable = false)
    var dative: String,

    @Column(name = "group_id", nullable = false)
    var groupId: Int,

    @Column(name = "gender")
    var gender: Boolean? = null,

    @Column(name = "username", nullable = false)
    var username: String,

    @Column(name = "identity_subject")
    val identitySubject: String? = null,

    @Column(name = "telegram_user_id")
    var telegramUserId: Long? = null,

    @Column(name = "telegram_username")
    var telegramUsername: String? = null,

    @Column(name = "chores_active", nullable = false)
    var choresActive: Boolean = true,
)

/**
 * Maps this row to [Person].
 *
 * @return domain person without account or Telegram fields.
 */
fun PersonEntity.toPerson() = Person(
    id = PersonId(id),
    name = name,
    groupId = GroupId(groupId),
    gender = gender.toGender(),
    dative = dative,
    username = username,
    choresActive = choresActive,
)
