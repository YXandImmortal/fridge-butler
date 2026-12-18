package com.yx.fridgebutler.health;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JVM 内存健康检查单元测试。
 */
class MemoryHealthIndicatorTest {

    private static final long MB = 1024L * 1024L;

    private final MemoryHealthIndicator indicator = new MemoryHealthIndicator(85, 95);

    @Test
    void lowHeapUsageReturnsOk() {
        Health health = indicator.evaluate(500 * MB, 1000 * MB, 42);

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.OK);
        Map<String, Object> metrics = metrics(health);
        assertThat(metrics).containsEntry("heapUsedMb", 500.0)
                .containsEntry("heapMaxMb", 1000.0)
                .containsEntry("usagePercent", 50.0)
                .containsEntry("threadCount", 42);
    }

    @Test
    void heapUsageAboveWarnThresholdReturnsWarn() {
        Health health = indicator.evaluate(900 * MB, 1000 * MB, 10);

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.WARN);
    }

    @Test
    void heapUsageAboveCriticalThresholdReturnsDown() {
        Health health = indicator.evaluate(960 * MB, 1000 * MB, 10);

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DOWN);
    }

    @Test
    void unknownHeapMaxReturnsUnknown() {
        Health health = indicator.evaluate(100 * MB, -1, 10);

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.UNKNOWN);
    }

    @Test
    void healthReadsRuntimeMemoryAndThreadMetrics() {
        Health health = indicator.health();

        assertThat(health.getStatus()).isIn(Status.UP, Status.DOWN);
        Map<String, Object> metrics = metrics(health);
        assertThat(metrics).containsKeys("heapUsedMb", "heapMaxMb", "usagePercent", "threadCount");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> metrics(Health health) {
        return (Map<String, Object>) health.getDetails().get(HealthCheckSupport.METRICS);
    }
}
