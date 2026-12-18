package com.yx.fridgebutler.health;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * API 请求健康检查。
 * <p>读取请求指标采集器中的近期请求错误率和平均耗时。</p>
 */
@Slf4j
@Component("apiHealthIndicator")
public class ApiHealthIndicator implements HealthIndicator {

    private final RequestMetricsCollector metricsCollector;
    private final long minimumRequests;
    private final double errorRateWarnPercent;
    private final double errorRateCriticalPercent;
    private final long latencyWarnMs;
    private final long latencyCriticalMs;

    public ApiHealthIndicator(RequestMetricsCollector metricsCollector,
                              @Value("${health.api.minimum-requests:20}") long minimumRequests,
                              @Value("${health.api.error-rate-warn-percent:5}") double errorRateWarnPercent,
                              @Value("${health.api.error-rate-critical-percent:20}") double errorRateCriticalPercent,
                              @Value("${health.api.latency-warn-ms:800}") long latencyWarnMs,
                              @Value("${health.api.latency-critical-ms:2000}") long latencyCriticalMs) {
        this.metricsCollector = metricsCollector;
        this.minimumRequests = minimumRequests;
        this.errorRateWarnPercent = errorRateWarnPercent;
        this.errorRateCriticalPercent = errorRateCriticalPercent;
        this.latencyWarnMs = latencyWarnMs;
        this.latencyCriticalMs = latencyCriticalMs;
    }

    @Override
    public Health health() {
        try {
            RequestMetricsCollector.Snapshot snapshot = metricsCollector.snapshot();
            Map<String, Object> metrics = new LinkedHashMap<>();
            metrics.put("requestCount", snapshot.requestCount());
            metrics.put("serverErrorCount", snapshot.serverErrorCount());
            metrics.put("errorRatePercent", snapshot.errorRatePercent());
            metrics.put("averageDurationMs", snapshot.averageDurationMs());
            metrics.put("maxDurationMs", snapshot.maxDurationMs());
            metrics.put("windowSeconds", snapshot.windowSeconds());
            if (snapshot.requestCount() < minimumRequests) {
                return HealthCheckSupport.up(HealthCheckSupport.UNKNOWN, "近期请求样本不足", metrics);
            }
            if (snapshot.errorRatePercent() >= errorRateCriticalPercent
                    || snapshot.averageDurationMs() >= latencyCriticalMs) {
                return HealthCheckSupport.down(HealthCheckSupport.DOWN,
                        "近期 API 错误率或平均耗时超过阈值", metrics);
            }
            if (snapshot.errorRatePercent() >= errorRateWarnPercent
                    || snapshot.averageDurationMs() >= latencyWarnMs) {
                return HealthCheckSupport.up(HealthCheckSupport.WARN,
                        "近期 API 错误率或平均耗时偏高", metrics);
            }
            return HealthCheckSupport.up(HealthCheckSupport.OK, "近期 API 请求状态正常", metrics);
        } catch (Exception e) {
            log.warn("API 健康检查失败：{}", e.getClass().getSimpleName());
            return HealthCheckSupport.down(HealthCheckSupport.DOWN, "API 健康检查异常", Map.of());
        }
    }
}
