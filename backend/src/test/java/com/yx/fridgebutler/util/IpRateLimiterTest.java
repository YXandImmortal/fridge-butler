package com.yx.fridgebutler.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 按 IP 固定窗口限流器测试。
 */
class IpRateLimiterTest {

    @Test
    void shouldAllowUpToLimitWithinWindow() {
        IpRateLimiter limiter = new IpRateLimiter(60_000L, 3);

        assertThat(limiter.tryAcquire("10.0.0.1")).isTrue();
        assertThat(limiter.tryAcquire("10.0.0.1")).isTrue();
        assertThat(limiter.tryAcquire("10.0.0.1")).isTrue();
        assertThat(limiter.tryAcquire("10.0.0.1")).isFalse();
    }

    @Test
    void shouldUseDefaultLimitOfTenPerWindow() {
        IpRateLimiter limiter = new IpRateLimiter();

        for (int i = 0; i < 10; i++) {
            assertThat(limiter.tryAcquire("10.0.0.2")).as("第 %d 次请求", i + 1).isTrue();
        }
        assertThat(limiter.tryAcquire("10.0.0.2")).isFalse();
    }

    @Test
    void shouldCountEachIpIndependently() {
        IpRateLimiter limiter = new IpRateLimiter(60_000L, 1);

        assertThat(limiter.tryAcquire("10.0.0.3")).isTrue();
        assertThat(limiter.tryAcquire("10.0.0.4")).isTrue();
        assertThat(limiter.tryAcquire("10.0.0.3")).isFalse();
        assertThat(limiter.tryAcquire("10.0.0.4")).isFalse();
    }

    @Test
    void shouldTreatNullAndBlankIpAsSameUnknownKey() {
        IpRateLimiter limiter = new IpRateLimiter(60_000L, 1);

        assertThat(limiter.tryAcquire(null)).isTrue();
        assertThat(limiter.tryAcquire("   ")).isFalse();
    }

    @Test
    void shouldResetQuotaAfterWindowExpires() throws InterruptedException {
        IpRateLimiter limiter = new IpRateLimiter(50L, 1);

        assertThat(limiter.tryAcquire("10.0.0.5")).isTrue();
        assertThat(limiter.tryAcquire("10.0.0.5")).isFalse();

        Thread.sleep(80L);

        assertThat(limiter.tryAcquire("10.0.0.5")).isTrue();
    }
}
