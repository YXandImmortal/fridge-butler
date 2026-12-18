package com.yx.fridgebutler.health;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * API 请求指标采集器单元测试。
 */
class RequestMetricsCollectorTest {

    @Test
    void aggregatesRequestsWithinWindow() {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        for (int i = 0; i < 4; i++) {
            collector.record(100, 200, "/api/items");
        }
        collector.record(500, 500, "/api/items");

        RequestMetricsCollector.Snapshot snapshot = collector.snapshot();

        assertThat(snapshot.requestCount()).isEqualTo(5);
        assertThat(snapshot.serverErrorCount()).isEqualTo(1);
        assertThat(snapshot.errorRatePercent()).isEqualTo(20.0);
        assertThat(snapshot.averageDurationMs()).isEqualTo(180.0);
        assertThat(snapshot.maxDurationMs()).isEqualTo(500);
        assertThat(snapshot.windowSeconds()).isEqualTo(300);
    }

    @Test
    void ignoresActuatorAndHealthProbeUris() {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        collector.record(10, 200, "/api/actuator/health");
        collector.record(10, 200, "/actuator/health/liveness");
        collector.record(10, 200, "/actuator");
        collector.record(10, 200, "/api/actuator");
        collector.record(20, 200, "/api/admin/health/overview");

        RequestMetricsCollector.Snapshot snapshot = collector.snapshot();

        assertThat(snapshot.requestCount()).isEqualTo(1);
        assertThat(snapshot.averageDurationMs()).isEqualTo(20.0);
    }

    @Test
    void dropsRequestsOlderThanWindow() {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        long now = System.currentTimeMillis();
        collector.recordAt(now - 320_000L, 999, 500, "/api/old");
        collector.recordAt(now - 299_000L, 100, 200, "/api/recent");

        RequestMetricsCollector.Snapshot snapshot = collector.snapshot();

        assertThat(snapshot.requestCount()).isEqualTo(1);
        assertThat(snapshot.serverErrorCount()).isZero();
        assertThat(snapshot.averageDurationMs()).isEqualTo(100.0);
        assertThat(snapshot.maxDurationMs()).isEqualTo(100);
    }

    @Test
    void ignoresNegativeDuration() {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        collector.record(-50, 200, "/api/items");

        RequestMetricsCollector.Snapshot snapshot = collector.snapshot();

        assertThat(snapshot.requestCount()).isEqualTo(1);
        assertThat(snapshot.averageDurationMs()).isZero();
        assertThat(snapshot.maxDurationMs()).isZero();
    }

    @Test
    void concurrentRecordsAreCountedSafely() throws Exception {
        RequestMetricsCollector collector = new RequestMetricsCollector(300);
        int threads = 4;
        int perThread = 100;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    startGate.await();
                    for (int j = 0; j < perThread; j++) {
                        collector.record(10, 200, "/api/items");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        startGate.countDown();
        assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
        executor.shutdownNow();

        assertThat(collector.snapshot().requestCount()).isEqualTo(threads * perThread);
    }
}
