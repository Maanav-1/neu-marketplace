package com.neumarket.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.orm.jpa.hibernate.SpringImplicitNamingStrategy;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Runs the migrations against a real MySQL or TiDB server and checks that the result matches the
 * entities. H2 cannot stand in for them, so this is skipped unless MIGRATION_TEST_DB_URL is set,
 * for example to jdbc:mysql://localhost:3306. The server needs a root user without a password.
 * The pull request workflow does this.
 */
@EnabledIfEnvironmentVariable(named = "MIGRATION_TEST_DB_URL", matches = ".+")
class MigrationTest {

  private static final String DATABASE = "neu_marketplace_migration_test";

  private final DriverManagerDataSource dataSource =
      new DriverManagerDataSource(System.getenv("MIGRATION_TEST_DB_URL") + "/" + DATABASE, "root", "");
  private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

  // The same settings as in application-prod.yml
  private final Flyway flyway = Flyway.configure()
      .dataSource(dataSource)
      .baselineOnMigrate(true)
      .baselineVersion("1")
      .load();

  @BeforeEach
  void createEmptyDatabase() {
    JdbcTemplate server = new JdbcTemplate(
        new DriverManagerDataSource(System.getenv("MIGRATION_TEST_DB_URL"), "root", ""));
    server.execute("DROP DATABASE IF EXISTS " + DATABASE);
    server.execute("CREATE DATABASE " + DATABASE + " CHARACTER SET utf8mb4 COLLATE utf8mb4_bin");
  }

  /** What production looked like before Flyway: the original tables with rows, and no history table. */
  private void createDatabaseFromBeforeFlyway() {
    new ResourceDatabasePopulator(new ClassPathResource("db/migration/V1__Initial_schema.sql")).execute(dataSource);
    jdbc.update("INSERT INTO users (id, email, password_hash, name, role, email_verified, blocked, created_at) "
        + "VALUES (1, 'student@example.com', 'hash', 'Student', 'USER', 1, 0, NOW(6))");
    jdbc.update("INSERT INTO listings (id, user_id, title, price, category, `condition`, status, slug, created_at) "
        + "VALUES (1, 1, 'Desk lamp', 15.00, 'FURNITURE', 'GOOD', 'ACTIVE', 'desk-lamp', NOW(6))");
  }

  private List<String> appliedVersions() {
    return Arrays.stream(flyway.info().applied()).map(MigrationInfo::getVersion).map(Object::toString).toList();
  }

  /** Lets Hibernate compare every entity with the tables, which fails if a column is missing or has the wrong type. */
  private void assertSchemaMatchesEntities() {
    LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
    factory.setDataSource(dataSource);
    factory.setPackagesToScan("com.neumarket.model");
    factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
    factory.setJpaPropertyMap(Map.of(
        "hibernate.hbm2ddl.auto", "validate",
        "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy",
        "hibernate.implicit_naming_strategy", SpringImplicitNamingStrategy.class.getName()));

    assertThatCode(factory::afterPropertiesSet).doesNotThrowAnyException();
    factory.destroy();
  }

  @Test
  void anEmptyDatabaseGetsEveryMigration() {
    flyway.migrate();

    assertThat(appliedVersions()).startsWith("1", "2", "3");
    assertThat(flyway.info().applied()[0].getType().isBaseline()).isFalse();
    assertSchemaMatchesEntities();
  }

  @Test
  void aDatabaseFromBeforeFlywayIsBaselinedAndKeepsItsData() {
    createDatabaseFromBeforeFlyway();

    flyway.migrate();

    assertThat(appliedVersions()).startsWith("1", "2", "3");
    assertThat(flyway.info().applied()[0].getType().isBaseline()).as("version 1 is recorded, not run").isTrue();
    assertThat(jdbc.queryForObject("SELECT title FROM listings WHERE user_id = 1", String.class)).isEqualTo("Desk lamp");
    assertThat(jdbc.queryForMap("SELECT * FROM users WHERE id = 1"))
        .containsEntry("email", "student@example.com")
        .containsEntry("verification_attempts", null)
        .containsEntry("credentials_changed_at", null);
    assertSchemaMatchesEntities();
  }

  /** Hibernate may have added some or all of version 2's columns before Flyway was introduced. */
  @ParameterizedTest
  @ValueSource(strings = {
      "ADD COLUMN password_reset_attempts INT",
      "ADD COLUMN verification_attempts INT, ADD COLUMN password_reset_attempts INT, ADD COLUMN credentials_changed_at DATETIME(6)"
  })
  void columnsThatAlreadyExistAreLeftAlone(String existingColumns) {
    createDatabaseFromBeforeFlyway();
    jdbc.execute("ALTER TABLE users " + existingColumns);
    jdbc.update("UPDATE users SET password_reset_attempts = 3");

    flyway.migrate();

    assertThat(jdbc.queryForObject("SELECT password_reset_attempts FROM users", Integer.class)).isEqualTo(3);
    assertSchemaMatchesEntities();
  }

  @Test
  void migratingAgainDoesNothing() {
    flyway.migrate();

    assertThat(flyway.migrate().migrationsExecuted).isZero();
  }
}
