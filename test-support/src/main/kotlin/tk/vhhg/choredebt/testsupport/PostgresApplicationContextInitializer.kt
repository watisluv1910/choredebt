package tk.vhhg.choredebt.testsupport

import org.springframework.context.ApplicationContextInitializer
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.core.env.MapPropertySource

/**
 * Points a Spring test context at [SharedPostgres].
 *
 * Used by [PostgresIntegrationTest] via `@ContextConfiguration`.
 * Inserts a highest-precedence property source named `postgresTestcontainers`.
 *
 */
class PostgresApplicationContextInitializer : ApplicationContextInitializer<ConfigurableApplicationContext> {

    /**
     * Overlay datasource and Flyway properties onto the test environment.
     *
     * Sets:
     *
     * - `spring.datasource.url` / `username` / `password`
     *   from the shared container
     * - `spring.datasource.driver-class-name` to `org.postgresql.Driver`
     * - `spring.jpa.hibernate.ddl-auto` to `validate`
     * - `spring.flyway.enabled` to `true`
     * - `spring.test.database.replace` to `none`
     *
     * @param applicationContext context whose environment is mutated.
     */
    override fun initialize(applicationContext: ConfigurableApplicationContext) {
        val postgres = SharedPostgres.container
        applicationContext.environment.propertySources.addFirst(
            MapPropertySource(
                "postgresTestcontainers",
                mapOf(
                    "spring.datasource.url" to postgres.jdbcUrl,
                    "spring.datasource.username" to postgres.username,
                    "spring.datasource.password" to postgres.password,
                    "spring.datasource.driver-class-name" to "org.postgresql.Driver",
                    "spring.jpa.hibernate.ddl-auto" to "validate",
                    "spring.flyway.enabled" to "true",
                    "spring.test.database.replace" to "none",
                ),
            ),
        )
    }
}
