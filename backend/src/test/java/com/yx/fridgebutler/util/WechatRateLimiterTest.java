package com.yx.fridgebutler.util;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class WechatRateLimiterTest {

    @Test
    void shouldLimitPerIpWithinFixedWindowAndResetAfterWindow() {
        AtomicLong now = new AtomicLong(1000L);
        WechatRateLimiter limiter = new WechatRateLimiter(1000L, 2, now::get);

        assertThat(limiter.tryAcquire("203.0.113.1")).isTrue();
        assertThat(limiter.tryAcquire("203.0.113.1")).isTrue();
        assertThat(limiter.tryAcquire("203.0.113.1")).isFalse();
        assertThat(limiter.tryAcquire("203.0.113.2")).isTrue();

        now.set(2000L);
        assertThat(limiter.tryAcquire("203.0.113.1")).isTrue();
    }

    @Test
    void shouldShareUnknownBucketForBlankIps() {
        WechatRateLimiter limiter = new WechatRateLimiter(1000L, 1, () -> 0L);

        assertThat(limiter.tryAcquire(null)).isTrue();
        assertThat(limiter.tryAcquire(" ")).isFalse();
        assertThat(limiter.tryAcquire("")).isFalse();
        assertThat(limiter.tryAcquire("198.51.100.8")).isTrue();
    }
}
