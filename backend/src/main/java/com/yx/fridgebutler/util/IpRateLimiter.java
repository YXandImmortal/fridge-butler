package com.yx.fridgebutler.util;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基于内存的按 IP 固定窗口限流器。
 * <p>用于对验证码发送等敏感接口做粗粒度限流，降低批量探测与刷接口的成本。
 * 与 {@link EmailCaptchaManager} 一致，采用单实例内存实现。</p>
 */
@Component
public class IpRateLimiter {

    /**
     * 默认统计窗口时长（毫秒）。
     */
    private static final long DEFAULT_WINDOW_MILLIS = 60_000L;

    /**
     * 单个 IP 在一个窗口内允许的默认最大请求数。
     */
    private static final int DEFAULT_MAX_REQUESTS_PER_WINDOW = 10;

    /**
     * 触发惰性清理的条目阈值，避免长期运行后内存无限增长。
     */
    private static final int PRUNE_THRESHOLD = 10_000;

    private final long windowMillis;

    private final int maxRequestsPerWindow;

    private final Map<String, Counter> counters = new ConcurrentHashMap<>();

    /**
     * 使用默认配置（每分钟 10 次）。
     */
    public IpRateLimiter() {
        this(DEFAULT_WINDOW_MILLIS, DEFAULT_MAX_REQUESTS_PER_WINDOW);
    }

    /**
     * 指定窗口时长与上限，便于测试覆盖窗口过期等时间相关行为。
     *
     * @param windowMillis         窗口时长（毫秒）
     * @param maxRequestsPerWindow 单窗口最大请求数
     */
    IpRateLimiter(long windowMillis, int maxRequestsPerWindow) {
        this.windowMillis = windowMillis;
        this.maxRequestsPerWindow = maxRequestsPerWindow;
    }

    /**
     * 尝试占用一次配额。
     *
     * @param ip 客户端 IP，无法识别时传入 null 或空串
     * @return true 表示允许本次请求；false 表示该 IP 在当前窗口内已超出上限
     */
    public boolean tryAcquire(String ip) {
        String key = (ip == null || ip.isBlank()) ? "unknown" : ip;
        long now = System.currentTimeMillis();

        if (counters.size() > PRUNE_THRESHOLD) {
            counters.entrySet().removeIf(entry -> now - entry.getValue().windowStart >= windowMillis);
        }

        final boolean[] allowed = {true};
        counters.compute(key, (_, existing) -> {
            if (existing == null || now - existing.windowStart >= windowMillis) {
                return new Counter(now, 1);
            }
            if (existing.count >= maxRequestsPerWindow) {
                allowed[0] = false;
                return existing;
            }
            existing.count++;
            return existing;
        });
        return allowed[0];
    }

    /**
     * 单个 IP 的窗口计数。
     */
    private static final class Counter {

        private final long windowStart;

        private int count;

        private Counter(long windowStart, int count) {
            this.windowStart = windowStart;
            this.count = count;
        }
    }
}
