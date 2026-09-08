@file:Suppress("JpaDataSourceORMInspection")

package tk.vhhg.choredebt.db.entity

import jakarta.persistence.*
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.toGender

/**
 * JPA mapping of [Person] onto the `persons` table.
 *
 * One household member: display name, dative form, login `username`,
 * Argon2 `pwd_hash`, group membership, optional gender flag, and optional
 * Telegram identity. `chores_active` stores the person's assignment
 * participation preference. `toPerson()` does not copy password or
 * Telegram fields onto the domain type.
 *
 */
@Entity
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
    val name: String,

    @Column(name = "dative", nullable = false)
    val dative: String,

    @Column(name = "pwd_hash", nullable = false)
    val passwordHash: String,

    @Column(name = "group_id", nullable = false)
    val groupId: Int,

    @Column(name = "gender")
    val gender: Boolean? = null,

    @Column(name = "username", nullable = false)
    val username: String,

    @Column(name = "telegram_user_id")
    val telegramUserId: Long? = null,

    @Column(name = "telegram_username")
    val telegramUsername: String? = null,

    @Column(name = "chores_active", nullable = false)
    var choresActive: Boolean = true,
)

/**
 * Maps this row to [Person].
 *
 * @return domain person without password or Telegram fields.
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
