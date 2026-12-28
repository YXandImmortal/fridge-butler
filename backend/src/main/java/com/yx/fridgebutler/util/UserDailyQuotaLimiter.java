package com.yx.fridgebutler.util;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基于内存的按用户自然日配额限制器。
 * <p>用于限制图片识别等高成本 AI 能力的每日调用次数，避免单个用户刷接口。
 * 与 {@link IpRateLimiter} 一致采用单实例内存实现，多实例部署时各节点独立计数。</p>
 */
@Component
public class UserDailyQuotaLimiter {

    /**
     * 触发惰性清理的条目阈值，避免长期运行后内存无限增长。
     */
    private static final int PRUNE_THRESHOLD = 10_000;

    /**
     * 单个用户每天允许的最大次数，小于等于 0 表示不限制。
     */
    @Getter
    private final int dailyLimit;

    /**
     * 时钟，用于判断自然日切换。
     */
    private final Clock clock;

    private final Map<Long, DailyCounter> counters = new ConcurrentHashMap<>();

    /**
     * 使用配置中的每日上限。
     *
     * @param dailyLimit 单个用户每天允许的最大次数
     */
    @Autowired
    public UserDailyQuotaLimiter(@Value("${ai.image-recognition.daily-limit:20}") int dailyLimit) {
        this(dailyLimit, Clock.systemDefaultZone());
    }

    /**
     * 指定上限与时钟，便于测试覆盖跨天重置等时间相关行为。
     *
     * @param dailyLimit 单个用户每天允许的最大次数
     * @param clock      时钟
     */
    UserDailyQuotaLimiter(int dailyLimit, Clock clock) {
        this.dailyLimit = dailyLimit;
        this.clock = clock;
    }

    /**
     * 尝试占用一次配额。
     *
     * @param userId 用户 ID
     * @return true 表示允许本次调用；false 表示该用户今日已达上限或用户上下文缺失
     */
    public boolean tryAcquire(Long userId) {
        if (dailyLimit <= 0) {
            return true;
        }
        if (userId == null) {
            return false;
        }
        LocalDate today = LocalDate.now(clock);
        if (counters.size() > PRUNE_THRESHOLD) {
            counters.entrySet().removeIf(entry -> !entry.getValue().date.equals(today));
        }

        final boolean[] allowed = {true};
        counters.compute(userId, (_, existing) -> {
            if (existing == null || !existing.date.equals(today)) {
                return new DailyCounter(today, 1);
            }
            if (existing.count >= dailyLimit) {
                allowed[0] = false;
                return existing;
            }
            existing.count++;
            return existing;
        });
        return allowed[0];
    }

    /**
     * 归还一次配额，用于调用失败时回滚，避免用户为失败的请求占用额度。
     *
     * @param userId 用户 ID
     */
    public void refund(Long userId) {
        if (userId == null) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        counters.computeIfPresent(userId, (_, existing) -> {
            if (!existing.date.equals(today) || existing.count <= 0) {
                return existing;
            }
            existing.count--;
            return existing;
        });
    }

    /**
     * 单个用户的当日计数。
     */
    private static final class DailyCounter {

        private final LocalDate date;

        private int count;

        private DailyCounter(LocalDate date, int count) {
            this.date = date;
            this.count = count;
        }
    }
}
