package com.yx.fridgebutler.util;

import com.yx.fridgebutler.config.WechatMiniProgramProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * 微信小程序认证接口的按 IP 固定窗口限流器。
 * <p>与邮箱验证码限流器独立，避免共享配额。</p>
 */
@Component
public class WechatRateLimiter {

    private static final long DEFAULT_WINDOW_MILLIS = 60_000L;

    private final long windowMillis;
    private final int maxRequestsPerWindow;
    private final LongSupplier nowMillisProvider;
    private final Map<String, Counter> counters = new ConcurrentHashMap<>();

    @Autowired
    public WechatRateLimiter(WechatMiniProgramProperties properties) {
        this(DEFAULT_WINDOW_MILLIS, Math.max(1, properties.getRateLimitPerMinute()), System::currentTimeMillis);
    }

    /**
     * 包级可见构造器，便于测试控制窗口与阈值。
     */
    WechatRateLimiter(long windowMillis, int maxRequestsPerWindow) {
        this(windowMillis, maxRequestsPerWindow, System::currentTimeMillis);
    }

    /**
     * 包级可见构造器，便于测试注入可控时钟。
     */
    WechatRateLimiter(long windowMillis, int maxRequestsPerWindow, LongSupplier nowMillisProvider) {
        this.windowMillis = windowMillis;
        this.maxRequestsPerWindow = maxRequestsPerWindow;
        this.nowMillisProvider = nowMillisProvider;
    }

    /**
     * 尝试占用一次配额。
     *
     * @param ip 客户端 IP，空值按 unknown 处理
     * @return true 表示允许请求
     */
    public boolean tryAcquire(String ip) {
        String key = (ip == null || ip.isBlank()) ? "unknown" : ip;
        long now = nowMillisProvider.getAsLong();
        if (counters.size() > 10_000) {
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

    private static final class Counter {
        private final long windowStart;
        private int count;

        private Counter(long windowStart, int count) {
            this.windowStart = windowStart;
            this.count = count;
        }
    }
}
