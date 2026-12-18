package com.yx.fridgebutler.health;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 邮件服务健康检查单元测试。
 */
@ExtendWith(MockitoExtension.class)
class MailHealthIndicatorTest {

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Mock
    private JavaMailSender mailSender;

    @Test
    void disabledWhenCheckSwitchOff() {
        MailHealthIndicator indicator = new MailHealthIndicator(mailSenderProvider, false, "smtp.example.com");

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DISABLED);
        verifyNoInteractions(mailSenderProvider, mailSender);
    }

    @Test
    void disabledWhenMailSenderMissing() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(null);
        MailHealthIndicator indicator = new MailHealthIndicator(mailSenderProvider, true, "smtp.example.com");

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DISABLED);
    }

    @Test
    void disabledWhenMailHostBlank() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        MailHealthIndicator indicator = new MailHealthIndicator(mailSenderProvider, true, " ");

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DISABLED);
    }

    @Test
    void configuredMailReturnsOkWithoutSendingMail() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        MailHealthIndicator indicator = new MailHealthIndicator(mailSenderProvider, true, "smtp.example.com");

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.OK);
        assertThat(metrics(health)).containsEntry("configured", true);
        verifyNoInteractions(mailSender);
    }

    @Test
    void providerFailureReturnsDown() {
        when(mailSenderProvider.getIfAvailable()).thenThrow(new IllegalStateException("boom"));
        MailHealthIndicator indicator = new MailHealthIndicator(mailSenderProvider, true, "smtp.example.com");

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails().get(HealthCheckSupport.MESSAGE)).isEqualTo("邮件健康检查异常");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> metrics(Health health) {
        return (Map<String, Object>) health.getDetails().get(HealthCheckSupport.METRICS);
    }
}
