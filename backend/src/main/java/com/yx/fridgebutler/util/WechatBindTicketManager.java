package com.yx.fridgebutler.util;

import com.yx.fridgebutler.config.WechatMiniProgramProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * 微信手机号绑定票据管理器。
 * <p>单实例内存存储短期不可猜测票据，票据绑定 AppID/openid/unionid，成功绑定后一次性消费。</p>
 */
@Component
public class WechatBindTicketManager {

    private final long ttlMillis;
    private final int maxAttempts;
    private final LongSupplier nowMillisProvider;
    private final Map<String, TicketEntry> tickets = new HashMap<>();

    @Autowired
    public WechatBindTicketManager(WechatMiniProgramProperties properties) {
        this(Math.max(1L, properties.getBindTicketTtlSeconds()) * 1000L,
                Math.max(1, properties.getBindTicketMaxAttempts()),
                System::currentTimeMillis);
    }

    /**
     * 包级可见构造器，便于测试控制时钟与配置。
     */
    WechatBindTicketManager(long ttlMillis, int maxAttempts, LongSupplier nowMillisProvider) {
        this.ttlMillis = ttlMillis;
        this.maxAttempts = maxAttempts;
        this.nowMillisProvider = nowMillisProvider;
    }

    /**
     * 创建绑定票据。
     */
    public synchronized BindTicket create(String appId, String openid, String unionid) {
        long now = nowMillisProvider.getAsLong();
        prune(now);
        String ticket = UUID.randomUUID().toString().replace("-", "");
        long expireAt = now + ttlMillis;
        tickets.put(ticket, new TicketEntry(appId, openid, unionid, expireAt));
        return new BindTicket(ticket, appId, openid, unionid, expireAt);
    }

    /**
     * 查询仍有效的绑定票据。
     */
    public synchronized BindTicket findValid(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return null;
        }
        long now = nowMillisProvider.getAsLong();
        prune(now);
        TicketEntry entry = tickets.get(ticket);
        if (entry == null || entry.expiresAtMillis <= now) {
            if (entry != null) {
                tickets.remove(ticket);
            }
            return null;
        }
        return new BindTicket(ticket, entry.appId, entry.openid, entry.unionid, entry.expiresAtMillis);
    }

    /**
     * 记录一次失败的手机号换取尝试；达到上限后移除票据。
     */
    public synchronized void recordAttempt(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return;
        }
        long now = nowMillisProvider.getAsLong();
        TicketEntry entry = tickets.get(ticket);
        if (entry == null) {
            return;
        }
        if (entry.expiresAtMillis <= now) {
            tickets.remove(ticket);
            return;
        }
        entry.attempts++;
        if (entry.attempts >= maxAttempts) {
            tickets.remove(ticket);
        }
    }

    /**
     * 原子消费票据；过期或不存在返回 false。
     */
    public synchronized boolean consume(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return false;
        }
        long now = nowMillisProvider.getAsLong();
        TicketEntry entry = tickets.get(ticket);
        if (entry == null || entry.expiresAtMillis <= now) {
            if (entry != null) {
                tickets.remove(ticket);
            }
            return false;
        }
        tickets.remove(ticket);
        return true;
    }

    private void prune(long now) {
        if (tickets.size() < 256) {
            return;
        }
        tickets.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis <= now);
    }

    private static final class TicketEntry {
        private final String appId;
        private final String openid;
        private final String unionid;
        private final long expiresAtMillis;
        private int attempts;

        private TicketEntry(String appId, String openid, String unionid, long expiresAtMillis) {
            this.appId = appId;
            this.openid = openid;
            this.unionid = unionid;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    /**
     * 绑定票据数据。
     */
    public record BindTicket(String ticket, String appId, String openid, String unionid, long expireAtMillis) {
    }
}
