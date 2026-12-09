package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.SysOperLog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_oper_log_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class SysOperLogRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private SysOperLogRepository operLogRepository;

    @Test
    void shouldFilterLogsByKeywordMethodStatusAndTime() {
        SysOperLog first = saveLog("alice", "GET", "/api/fridges", 200, BASE_TIME);
        SysOperLog failure = saveLog("bob", "POST", "/api/items", 500, BASE_TIME.plusSeconds(3600));
        SysOperLog latest = saveLog("alice-admin", "GET", "/api/users", 201, BASE_TIME.plusSeconds(7200));

        assertThat(operLogRepository.findByConditions(
                "alice", "GET", 200, 299, BASE_TIME, BASE_TIME.plusSeconds(7200),
                PageRequest.of(0, 10)).getContent())
                .extracting(SysOperLog::getId)
                .containsExactly(latest.getId(), first.getId());
        assertThat(operLogRepository.findByConditions(
                "/api/items", null, null, null, null, null, PageRequest.of(0, 10)).getContent())
                .extracting(SysOperLog::getId)
                .containsExactly(failure.getId());
        assertThat(operLogRepository.findByConditions(
                null, null, 400, 599, null, null, PageRequest.of(0, 10)).getContent())
                .extracting(SysOperLog::getId)
                .containsExactly(failure.getId());
        assertThat(operLogRepository.findByConditions(
                null, null, null, null, null, null, PageRequest.of(0, 10)).getTotalElements())
                .isEqualTo(3);
        assertThat(operLogRepository.findByConditions(
                "不存在", null, null, null, null, null, PageRequest.of(0, 10)).getContent())
                .isEmpty();
    }

    private SysOperLog saveLog(String username, String method, String uri,
                               int statusCode, Instant createTime) {
        return operLogRepository.save(SysOperLog.builder()
                .username(username)
                .method(method)
                .uri(uri)
                .statusCode(statusCode)
                .createTime(createTime)
                .build());
    }
}
