package tk.vhhg.choredebt.db.entity

import jakarta.persistence.*
import tk.vhhg.choredebt.model.GroupId
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.model.toGender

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
    val username: String
)

fun PersonEntity.toPerson() = Person(
    id = PersonId(id),
    name = name,
    groupId = GroupId(groupId),
    gender = gender.toGender(),
    dative = dative,
    username = username,
)
