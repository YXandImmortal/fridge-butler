package com.yx.fridgebutler.config;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.flyway.autoconfigure.FlywayProperties;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfSystemProperty(named = "mysql.it.enabled", matches = "true")
@TestPropertySource(properties = {
        "spring.profiles.active=default",
        "spring.datasource.url=jdbc:mysql://localhost:3306/fridge_butler_ai_test?serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.datasource.username=${DB_USERNAME:root}",
        "spring.datasource.password=${DB_PASSWORD:}",
        "spring.flyway.enabled=true",
        "spring.flyway.locations=classpath:db/migration",
        "spring.flyway.baseline-version=1",
        "spring.flyway.validate-on-migrate=true",
        "spring.flyway.clean-disabled=true",
        "spring.jpa.hibernate.ddl-auto=none"
})
class FlywayAutoConfigurationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private FlywayProperties flywayProperties;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldBindPropertiesAndMigrateAutomaticallyOnStartup() {
        assertThat(flyway).isNotNull();
        assertThat(flywayProperties.getLocations()).contains("classpath:db/migration");
        assertThat(flywayProperties.getBaselineVersion()).isEqualTo("1");
        assertThat(flywayProperties.isValidateOnMigrate()).isTrue();
        assertThat(flywayProperties.isCleanDisabled()).isTrue();

        List<String> versions = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank",
                String.class);
        assertThat(versions).contains("1", "2", "3", "4", "5", "6");
    }
}
