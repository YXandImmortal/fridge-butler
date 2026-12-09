package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.AiRequestLog;
import com.yx.fridgebutler.enums.AiProvider;
import com.yx.fridgebutler.enums.AiRequestStatus;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfSystemProperty(named = "mysql.it.enabled", matches = "true")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/fridge_butler_ai_test?serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.datasource.username=${DB_USERNAME:root}",
        "spring.datasource.password=${DB_PASSWORD:}",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=none"
})
class AiRequestLogMySqlRepositoryTest {

    @Autowired
    private AiRequestLogRepository requestLogRepository;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void setUp() {
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .cleanDisabled(true)
                .load()
                .migrate();
        requestLogRepository.deleteAll();
    }

    @AfterEach
    void tearDown() {
        requestLogRepository.deleteAll();
    }

    @Test
    void shouldGroupTrendByShanghaiDateAcrossUtcBoundaries() {
        saveLog(AiRequestStatus.SUCCESS, "2026-11-30T15:59:59Z");
        saveLog(AiRequestStatus.SUCCESS, "2026-11-30T16:00:00Z");
        saveLog(AiRequestStatus.FAILURE, "2026-12-01T15:59:59Z");
        saveLog(AiRequestStatus.SUCCESS, "2026-12-01T16:00:00Z");
        saveLog(AiRequestStatus.FAILURE, "2026-12-02T15:59:59Z");
        saveLog(AiRequestStatus.SUCCESS, "2026-12-02T16:00:00Z");
        entityManager.flush();

        List<Object[]> rows = requestLogRepository.findTrendSince(
                Instant.parse("2026-11-30T16:00:00Z"));

        assertThat(rows).hasSize(3);
        assertTrendRow(rows.get(0), "2026-12-01", 2, 1, 1);
        assertTrendRow(rows.get(1), "2026-12-02", 2, 1, 1);
        assertTrendRow(rows.get(2), "2026-12-03", 1, 1, 0);
    }

    private void assertTrendRow(Object[] row, String date, long total, long success, long failure) {
        assertThat(row[0].toString()).isEqualTo(date);
        assertThat(((Number) row[1]).longValue()).isEqualTo(total);
        assertThat(((Number) row[2]).longValue()).isEqualTo(success);
        assertThat(((Number) row[3]).longValue()).isEqualTo(failure);
    }

    private void saveLog(AiRequestStatus status, String createTime) {
        requestLogRepository.save(AiRequestLog.builder()
                .provider(AiProvider.DEEPSEEK)
                .model("deepseek-v4-pro")
                .status(status)
                .createTime(Instant.parse(createTime))
                .build());
    }
}
