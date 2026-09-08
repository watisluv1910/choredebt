@file:Suppress("JpaDataSourceORMInspection")

package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.SequenceGenerator
import jakarta.persistence.Table

/**
 * JPA row on `group_passwords`: plaintext join code for a household group.
 *
 * There is no dedicated domain type; [tk.vhhg.choredebt.port.GroupPasswordRepository]
 * exposes `groupId` and the password string.
 *
 */
@Entity
@Table(name = "group_passwords")
class GroupPasswordEntity(
    @Id
    @GeneratedValue(
        strategy = GenerationType.SEQUENCE,
        generator = "group_password_seq"

    )
    @SequenceGenerator(
        name = "group_password_seq",
        sequenceName = "grp_password_id_seq",
        allocationSize = 1
    )
    val id: Int = 0,
    @Column(name = "group_id")
    val groupId: Int,
    @Column(name = "password")
    val password: String
)
