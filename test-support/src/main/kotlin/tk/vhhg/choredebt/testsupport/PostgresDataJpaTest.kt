package tk.vhhg.choredebt.testsupport

import org.springframework.boot.autoconfigure.ImportAutoConfiguration
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.data.jpa.repository.config.EnableJpaRepositories

/**
 * JPA slice tests against the shared PostgreSQL container, with Flyway applied.
 *
 * Extends [PostgresIntegrationTest] so [SharedPostgres] is wired
 * in. `@DataJpaTest` does not replace the datasource
 * (`replace = NONE`). Entities and Spring Data repositories are scanned
 * from `tk.vhhg.choredebt.db`. [FlywayAutoConfiguration] is
 * imported so migrations run before tests.
 *
 */
@DataJpaTest
@EntityScan(basePackages = ["tk.vhhg.choredebt.db"])
@EnableJpaRepositories(basePackages = ["tk.vhhg.choredebt.db"])
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration::class)
abstract class PostgresDataJpaTest : PostgresIntegrationTest()
