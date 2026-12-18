package com.yx.fridgebutler.util;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class WechatBindTicketManagerTest {

    @Test
    void shouldCreateFindAndExpireTicket() {
        AtomicLong now = new AtomicLong(1_000_000L);
        WechatBindTicketManager manager = new WechatBindTicketManager(300_000L, 5, now::get);

        WechatBindTicketManager.BindTicket ticket = manager.create("wx-app", "openid-1", "unionid-1");

        assertThat(ticket.ticket()).isNotBlank();
        assertThat(ticket.appId()).isEqualTo("wx-app");
        assertThat(ticket.openid()).isEqualTo("openid-1");
        assertThat(ticket.unionid()).isEqualTo("unionid-1");
        assertThat(ticket.expireAtMillis()).isEqualTo(1_300_000L);

        WechatBindTicketManager.BindTicket found = manager.findValid(ticket.ticket());
        assertThat(found).isNotNull();
        assertThat(found.ticket()).isEqualTo(ticket.ticket());
        assertThat(found.appId()).isEqualTo("wx-app");
        assertThat(found.openid()).isEqualTo("openid-1");
        assertThat(found.unionid()).isEqualTo("unionid-1");

        now.set(1_300_000L);
        assertThat(manager.findValid(ticket.ticket())).isNull();
    }

    @Test
    void shouldRejectBlankUnknownAndConsumedTicket() {
        AtomicLong now = new AtomicLong(0L);
        WechatBindTicketManager manager = new WechatBindTicketManager(60_000L, 5, now::get);

        assertThat(manager.findValid(null)).isNull();
        assertThat(manager.findValid(" ")).isNull();
        assertThat(manager.findValid("missing")).isNull();
        assertThat(manager.consume("missing")).isFalse();

        WechatBindTicketManager.BindTicket ticket = manager.create("wx-app", "openid-2", null);
        assertThat(manager.consume(ticket.ticket())).isTrue();
        assertThat(manager.consume(ticket.ticket())).isFalse();
        assertThat(manager.findValid(ticket.ticket())).isNull();
    }

    @Test
    void shouldRemoveTicketAfterMaxFailedAttempts() {
        AtomicLong now = new AtomicLong(0L);
        WechatBindTicketManager manager = new WechatBindTicketManager(60_000L, 3, now::get);
        WechatBindTicketManager.BindTicket ticket = manager.create("wx-app", "openid-3", null);

        manager.recordAttempt(ticket.ticket());
        manager.recordAttempt(ticket.ticket());
        assertThat(manager.findValid(ticket.ticket())).isNotNull();

        manager.recordAttempt(ticket.ticket());
        assertThat(manager.findValid(ticket.ticket())).isNull();
        assertThat(manager.consume(ticket.ticket())).isFalse();
    }
}
