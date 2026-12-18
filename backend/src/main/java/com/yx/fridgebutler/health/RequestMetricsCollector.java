package com.yx.fridgebutler.health;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * API 请求指标采集器。
 * <p>基于内存滑动时间桶统计近期请求数、5xx 数量与耗时，应用重启后清零。</p>
 */
@Component
public class RequestMetricsCollector {

    /** 时间桶大小（10 秒） */
    private static final long BUCKET_MILLIS = 10_000L;

    private final long windowSeconds;
    private final Map<Long, Bucket> buckets = new HashMap<>();

    public RequestMetricsCollector(@Value("${health.api.window-seconds:300}") long windowSeconds) {
        this.windowSeconds = Math.max(1L, windowSeconds);
    }

    /**
     * 记录一次请求；Actuator 探活/健康端点自身请求不计入统计。
     *
     * @param durationMs 请求耗时（毫秒）
     * @param statusCode 响应状态码
     * @param uri        请求 URI
     */
    public void record(long durationMs, int statusCode, String uri) {
        recordAt(System.currentTimeMillis(), durationMs, statusCode, uri);
    }

    /**
     * 按指定时间戳记录一次请求（包级可见，便于单元测试控制时间窗口）。
     *
     * @param nowMillis  请求发生时间戳（毫秒）
     * @param durationMs 请求耗时（毫秒）
     * @param statusCode 响应状态码
     * @param uri        请求 URI
     */
    synchronized void recordAt(long nowMillis, long durationMs, int statusCode, String uri) {
        if (isIgnoredUri(uri)) {
            return;
        }
        long now = nowMillis;
        prune(now);
        long bucketIndex = now / BUCKET_MILLIS;
        Bucket bucket = buckets.computeIfAbsent(bucketIndex, key -> new Bucket());
        bucket.total++;
        if (statusCode >= 500) {
            bucket.serverErrors++;
        }
        long safeDuration = Math.max(0L, durationMs);
        bucket.sumDuration += safeDuration;
        if (safeDuration > bucket.maxDuration) {
            bucket.maxDuration = safeDuration;
        }
    }

    /**
     * 获取当前时间窗口内的请求指标快照。
     */
    public synchronized Snapshot snapshot() {
        long now = System.currentTimeMillis();
        prune(now);
        long total = 0;
        long serverErrors = 0;
        long sumDuration = 0;
        long maxDuration = 0;
        for (Bucket bucket : buckets.values()) {
            total += bucket.total;
            serverErrors += bucket.serverErrors;
            sumDuration += bucket.sumDuration;
            maxDuration = Math.max(maxDuration, bucket.maxDuration);
        }
        double errorRate = total > 0 ? HealthCheckSupport.round1(serverErrors * 100.0 / total) : 0.0;
        double averageDuration = total > 0 ? HealthCheckSupport.round1((double) sumDuration / total) : 0.0;
        return new Snapshot(total, serverErrors, errorRate, averageDuration, maxDuration, windowSeconds);
    }

    private boolean isIgnoredUri(String uri) {
        return uri != null && (uri.startsWith("/api/actuator/") || uri.startsWith("/actuator/")
                || uri.equals("/api/actuator") || uri.equals("/actuator"));
    }

    private void prune(long now) {
        long cutoff = (now - windowSeconds * 1000L) / BUCKET_MILLIS;
        Iterator<Map.Entry<Long, Bucket>> iterator = buckets.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getKey() < cutoff) {
                iterator.remove();
            }
        }
    }

    private static final class Bucket {
        private long total;
        private long serverErrors;
        private long sumDuration;
        private long maxDuration;
    }

    /**
     * 请求指标快照。
     */
    public record Snapshot(long requestCount, long serverErrorCount, double errorRatePercent,
                           double averageDurationMs, long maxDurationMs, long windowSeconds) {
    }
}
