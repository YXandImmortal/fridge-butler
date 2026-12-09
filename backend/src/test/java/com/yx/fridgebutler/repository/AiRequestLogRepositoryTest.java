package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.AiRequestLog;
import com.yx.fridgebutler.enums.AiProvider;
import com.yx.fridgebutler.enums.AiRequestStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_ai_request_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class AiRequestLogRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private AiRequestLogRepository requestLogRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldSummarizeEmptyAndMixedRequestLogs() {
        assertSummary(requestLogRepository.summarizeAll(), 0, 0, 0);

        saveLog(AiRequestStatus.SUCCESS, BASE_TIME);
        saveLog(AiRequestStatus.SUCCESS, BASE_TIME.plusSeconds(60));
        saveLog(AiRequestStatus.FAILURE, BASE_TIME.plusSeconds(120));
        entityManager.flush();

        assertSummary(requestLogRepository.summarizeAll(), 3, 2, 1);
    }

    @Test
    void shouldSummarizeSinceInclusiveStartTime() {
        saveLog(AiRequestStatus.SUCCESS, BASE_TIME.minusSeconds(1));
        saveLog(AiRequestStatus.FAILURE, BASE_TIME);
        saveLog(AiRequestStatus.SUCCESS, BASE_TIME.plusSeconds(60));
        entityManager.flush();

        assertSummary(requestLogRepository.summarizeSince(BASE_TIME), 2, 1, 1);
        assertSummary(requestLogRepository.summarizeSince(BASE_TIME.plusSeconds(120)), 0, 0, 0);
    }

    private void assertSummary(List<Object[]> rows, long total, long success, long failure) {
        assertThat(rows).hasSize(1);
        Object[] summary = rows.getFirst();
        assertThat(((Number) summary[0]).longValue()).isEqualTo(total);
        assertThat(((Number) summary[1]).longValue()).isEqualTo(success);
        assertThat(((Number) summary[2]).longValue()).isEqualTo(failure);
    }

    private void saveLog(AiRequestStatus status, Instant createTime) {
        requestLogRepository.save(AiRequestLog.builder()
                .provider(AiProvider.DEEPSEEK)
                .model("deepseek-v4-pro")
                .status(status)
                .createTime(createTime)
                .build());
    }
}
