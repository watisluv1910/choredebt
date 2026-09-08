package tk.vhhg.choredebt.testsupport

import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

/**
 * One PostgreSQL Testcontainers instance per test JVM, shared by every integration test class.
 *
 * The container is started lazily on first access to [container].
 * Database name, username, and password are all `choredebt`. JDBC
 * settings are applied by [PostgresApplicationContextInitializer].
 *
 */
object SharedPostgres {
    /**
     * Shared container, started once when first read.
     *
     * Image [IMAGE], database `choredebt`, user `choredebt`,
     * password `choredebt`.
     *
     */
    val container: PostgreSQLContainer by lazy {
        PostgreSQLContainer(DockerImageName.parse(IMAGE))
            .withDatabaseName("choredebt")
            .withUsername("choredebt")
            .withPassword("choredebt")
            .apply { start() }
    }

    /**
     * Docker image tag used for the shared container.
     */
    const val IMAGE = "postgres:18.3"
}
