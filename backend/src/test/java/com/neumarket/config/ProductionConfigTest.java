package com.neumarket.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Reads application-prod.yml as plain text properties; the prod profile itself is never started.
 */
class ProductionConfigTest {

  private static final String STORAGE_KEY = "azure.storage.connection-string";

  private PropertySourcesPropertyResolver prodProperties() throws IOException {
    MutablePropertySources sources = new MutablePropertySources();
    new YamlPropertySourceLoader()
        .load("prod", new ClassPathResource("application-prod.yml"))
        .forEach(sources::addLast);
    return new PropertySourcesPropertyResolver(sources);
  }

  @Test
  void storageConnectionStringHasNoFallback() throws IOException {
    PropertySourcesPropertyResolver properties = prodProperties();

    assertThatThrownBy(() -> properties.getRequiredProperty(STORAGE_KEY))
        .as("a missing storage setting must stop the app from starting")
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("AZURE_STORAGE_CONNECTION_STRING");
  }

  @Test
  void noStorageAccountKeyIsCommitted() throws IOException {
    String yaml = new ClassPathResource("application-prod.yml").getContentAsString(StandardCharsets.UTF_8);

    // Compared as a boolean so that a failing test can never print the key
    assertThat(yaml.contains("AccountKey=")).isFalse();
  }

  @Test
  void onlyFlywayChangesTheSchema() throws IOException {
    PropertySourcesPropertyResolver properties = prodProperties();

    assertThat(properties.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("none");
    // The existing database has version 1's tables but no history, so version 1 must not run there
    assertThat(properties.getProperty("spring.flyway.baseline-on-migrate")).isEqualTo("true");
    assertThat(properties.getProperty("spring.flyway.baseline-version")).isEqualTo("1");
  }
}
