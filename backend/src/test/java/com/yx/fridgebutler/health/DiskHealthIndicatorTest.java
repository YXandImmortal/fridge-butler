package com.yx.fridgebutler.health;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 磁盘空间健康检查单元测试。
 */
class DiskHealthIndicatorTest {

    @TempDir
    private Path tempDir;

    @Test
    void normalDiskReturnsOk() {
        DiskHealthIndicator indicator = new DiskHealthIndicator(tempDir.toString(), 101, 102);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.OK);
        Map<String, Object> metrics = metrics(health);
        double usage = ((Number) metrics.get("usagePercent")).doubleValue();
        assertThat(usage).isBetween(0.0, 100.0);
        assertThat(((Number) metrics.get("totalBytes")).longValue()).isPositive();
    }

    @Test
    void usageAboveWarnThresholdReturnsWarn() {
        DiskHealthIndicator indicator = new DiskHealthIndicator(tempDir.toString(), 0, 101);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.WARN);
    }

    @Test
    void usageAboveCriticalThresholdReturnsDown() {
        DiskHealthIndicator indicator = new DiskHealthIndicator(tempDir.toString(), 0, 0);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DOWN);
    }

    @Test
    void missingPathReturnsDown() {
        DiskHealthIndicator indicator = new DiskHealthIndicator(
                tempDir.resolve("not-exists").toString(), 80, 90);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails().get(HealthCheckSupport.MESSAGE)).isEqualTo("磁盘路径不可用");
    }

    @Test
    void regularFileAsPathReturnsDown() throws Exception {
        Path file = tempDir.resolve("disk.txt");
        Files.writeString(file, "data");
        DiskHealthIndicator indicator = new DiskHealthIndicator(file.toString(), 80, 90);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> metrics(Health health) {
        return (Map<String, Object>) health.getDetails().get(HealthCheckSupport.METRICS);
    }
}
