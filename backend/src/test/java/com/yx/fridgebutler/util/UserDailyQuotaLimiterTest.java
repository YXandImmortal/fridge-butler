package com.yx.fridgebutler.util;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 按用户自然日配额限制器测试：上限、归还、跨天重置与不限流场景。
 */
class UserDailyQuotaLimiterTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Test
    void allowsUpToDailyLimitThenRejectsOtherUsersIndependently() {
        UserDailyQuotaLimiter limiter = new UserDailyQuotaLimiter(2, fixedClock("2026-01-01T10:00:00Z"));

        assertThat(limiter.tryAcquire(1L)).isTrue();
        assertThat(limiter.tryAcquire(1L)).isTrue();
        assertThat(limiter.tryAcquire(1L)).isFalse();
        assertThat(limiter.tryAcquire(2L)).isTrue();
        assertThat(limiter.getDailyLimit()).isEqualTo(2);
    }

    @Test
    void refundRestoresQuotaAndNeverDropsBelowZero() {
        UserDailyQuotaLimiter limiter = new UserDailyQuotaLimiter(1, fixedClock("2026-01-01T10:00:00Z"));

        assertThat(limiter.tryAcquire(1L)).isTrue();
        limiter.refund(1L);
        assertThat(limiter.tryAcquire(1L)).isTrue();

        limiter.refund(1L);
        limiter.refund(1L);
        assertThat(limiter.tryAcquire(1L)).isTrue();
        assertThat(limiter.tryAcquire(1L)).isFalse();
    }

    @Test
    void refundOnUnknownUserIsIgnored() {
        UserDailyQuotaLimiter limiter = new UserDailyQuotaLimiter(1, fixedClock("2026-01-01T10:00:00Z"));

        limiter.refund(99L);

        assertThat(limiter.tryAcquire(99L)).isTrue();
    }

    @Test
    void quotaResetsWhenDayChanges() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"), ZONE);
        UserDailyQuotaLimiter limiter = new UserDailyQuotaLimiter(1, clock);

        assertThat(limiter.tryAcquire(1L)).isTrue();
        assertThat(limiter.tryAcquire(1L)).isFalse();

        clock.setInstant(Instant.parse("2026-01-02T10:00:00Z"));

        assertThat(limiter.tryAcquire(1L)).isTrue();
    }

    @Test
    void nonPositiveLimitMeansUnlimitedAndNullUserIsRejectedWhenLimited() {
        UserDailyQuotaLimiter unlimited = new UserDailyQuotaLimiter(0, fixedClock("2026-01-01T10:00:00Z"));
        assertThat(unlimited.tryAcquire(1L)).isTrue();
        assertThat(unlimited.tryAcquire(null)).isTrue();

        UserDailyQuotaLimiter limited = new UserDailyQuotaLimiter(1, fixedClock("2026-01-01T10:00:00Z"));
        assertThat(limited.tryAcquire(null)).isFalse();
    }

    private Clock fixedClock(String instant) {
        return Clock.fixed(Instant.parse(instant), ZONE);
    }

    /**
     * 可调整时间的测试时钟。
     */
    private static final class MutableClock extends Clock {

        private final ZoneId zone;

        private Instant instant;

        private MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        private void setInstant(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
