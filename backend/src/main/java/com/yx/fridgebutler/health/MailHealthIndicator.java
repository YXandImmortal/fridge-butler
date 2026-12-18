package com.yx.fridgebutler.health;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 邮件服务健康检查。
 * <p>仅检查邮件发送器与 host 配置是否存在，不发送邮件、不发起 SMTP 网络探测。</p>
 */
@Slf4j
@Component("mailHealthIndicator")
public class MailHealthIndicator implements HealthIndicator {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final boolean enabledCheck;
    private final String mailHost;

    public MailHealthIndicator(ObjectProvider<JavaMailSender> mailSenderProvider,
                               @Value("${health.mail.enabled-check:true}") boolean enabledCheck,
                               @Value("${spring.mail.host:}") String mailHost) {
        this.mailSenderProvider = mailSenderProvider;
        this.enabledCheck = enabledCheck;
        this.mailHost = mailHost;
    }

    @Override
    public Health health() {
        try {
            if (!enabledCheck) {
                return HealthCheckSupport.up(HealthCheckSupport.DISABLED, "邮件健康检查已关闭",
                        Map.of("configured", false));
            }
            boolean senderAvailable = mailSenderProvider.getIfAvailable() != null;
            boolean hostConfigured = mailHost != null && !mailHost.isBlank();
            if (!senderAvailable || !hostConfigured) {
                return HealthCheckSupport.up(HealthCheckSupport.DISABLED, "邮件服务未配置",
                        Map.of("configured", false));
            }
            return HealthCheckSupport.up(HealthCheckSupport.OK, "邮件服务已配置（未执行 SMTP 探测）",
                    Map.of("configured", true));
        } catch (Exception e) {
            log.warn("邮件健康检查失败：{}", e.getClass().getSimpleName());
            return HealthCheckSupport.down(HealthCheckSupport.DOWN, "邮件健康检查异常", Map.of());
        }
    }
}
