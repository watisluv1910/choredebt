package tk.vhhg.choredebt.db.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.SequenceGenerator
import jakarta.persistence.Table
import tk.vhhg.choredebt.model.Theme

@Entity
@Table(name = "themes")
class ThemeEntity(
    @Id
    @GeneratedValue(
        strategy = GenerationType.SEQUENCE,
        generator = "themes_seq",
    )
    @SequenceGenerator(
        name = "themes_seq",
        sequenceName = "themes_id_seq",
        allocationSize = 1,
    )
    val id: Int = 0,
    @Column(name = "primary_color", nullable = false)
    val primaryColor: String,
    @Column(name = "secondary_color", nullable = false)
    val secondaryColor: String,
    @Column(name = "on_primary", nullable = false)
    val onPrimary: String,
    @Column(name = "on_secondary", nullable = false)
    val onSecondary: String,
    @Column(name = "error_color", nullable = false)
    val errorColor: String,
    @Column(name = "no_error", nullable = false)
    val noError: String,
)

fun ThemeEntity.toTheme() = Theme(
    primary = primaryColor,
    secondary = secondaryColor,
    onPrimary = onPrimary,
    onSecondary = onSecondary,
    error = errorColor,
    noError = noError,
)
