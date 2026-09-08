package tk.vhhg.choredebt.testsupport

import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration

/**
 * Base class for every Spring integration test that needs PostgreSQL.
 *
 * Activates the `test` profile and registers
 * [PostgresApplicationContextInitializer] so the context uses
 * [SharedPostgres]: a single Testcontainers instance per JVM. Flyway
 * then migrates against the same engine as production.
 *
 * Slice tests that only need JPA should extend [PostgresDataJpaTest]
 * instead.
 *
 */
@ActiveProfiles("test")
@ContextConfiguration(initializers = [PostgresApplicationContextInitializer::class])
abstract class PostgresIntegrationTest
