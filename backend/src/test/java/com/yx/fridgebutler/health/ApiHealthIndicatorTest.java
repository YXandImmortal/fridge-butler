package com.yx.fridgebutler.health;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * API 请求健康检查单元测试。
 */
class ApiHealthIndicatorTest {

    @Test
    void insufficientSamplesReturnsUnknown() {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        for (int i = 0; i < 5; i++) {
            collector.record(100, 200, "/api/items");
        }
        ApiHealthIndicator indicator = indicator(collector);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.UNKNOWN);
    }

    @Test
    void healthyRequestsReturnOk() {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        recordSamples(collector, 20, 100, 0);
        ApiHealthIndicator indicator = indicator(collector);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.OK);
    }

    @Test
    void errorRateAboveWarnThresholdReturnsWarn() {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        recordSamples(collector, 20, 100, 2);
        ApiHealthIndicator indicator = indicator(collector);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.WARN);
    }

    @Test
    void errorRateAboveCriticalThresholdReturnsDown() {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        recordSamples(collector, 20, 100, 4);
        ApiHealthIndicator indicator = indicator(collector);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DOWN);
    }

    @Test
    void latencyAboveWarnThresholdReturnsWarn() {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        recordSamples(collector, 20, 900, 0);
        ApiHealthIndicator indicator = indicator(collector);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.WARN);
    }

    @Test
    void latencyAboveCriticalThresholdReturnsDown() {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        recordSamples(collector, 20, 2100, 0);
        ApiHealthIndicator indicator = indicator(collector);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DOWN);
    }

    @Test
    void collectorFailureReturnsDown() {
        RequestMetricsCollector collector = mock(RequestMetricsCollector.class);
        when(collector.snapshot()).thenThrow(new IllegalStateException("boom"));
        ApiHealthIndicator indicator = indicator(collector);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails().get(HealthCheckSupport.MESSAGE)).isEqualTo("API 健康检查异常");
    }

    private ApiHealthIndicator indicator(RequestMetricsCollector collector) {
        return new ApiHealthIndicator(collector, 20, 5, 20, 800, 2000);
    }

    private void recordSamples(RequestMetricsCollector collector, int total, long durationMs, int serverErrors) {
        for (int i = 0; i < total; i++) {
            int status = i < serverErrors ? 500 : 200;
            collector.record(durationMs, status, "/api/items");
        }
    }
}
