package com.yx.fridgebutler.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.ScheduledExecutorService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmailCaptchaManagerTest {

    private EmailCaptchaManager captchaManager;

    @BeforeEach
    void setUp() {
        captchaManager = new EmailCaptchaManager();
    }

    @AfterEach
    void tearDown() {
        ScheduledExecutorService scheduler = (ScheduledExecutorService) ReflectionTestUtils.getField(
                captchaManager, "cleanupScheduler");
        assertThat(scheduler).isNotNull();
        scheduler.shutdownNow();
    }

    @Test
    void shouldGenerateNormalizeVerifyAndConsumeCaptcha() {
        String code = captchaManager.generateCaptcha("REGISTER", " User@Example.com ");

        assertThat(code).matches("\\d{6}");
        assertThat(captchaManager.getActiveCaptchaCount()).isEqualTo(1);
        assertThat(captchaManager.verifyCaptcha("REGISTER", "user@example.com", code)).isTrue();
        assertThat(captchaManager.getActiveCaptchaCount()).isZero();
        assertThat(captchaManager.verifyCaptcha("REGISTER", "user@example.com", code)).isFalse();
    }

    @Test
    void shouldLimitFrequencyAndAllowRegenerationAfterClear() {
        captchaManager.generateCaptcha("RESET", "user@example.com");

        assertThatThrownBy(() -> captchaManager.generateCaptcha("RESET", "user@example.com"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("发送过于频繁");

        captchaManager.clearCaptcha("RESET", "user@example.com");
        String newCode = captchaManager.generateCaptcha("RESET", "user@example.com");
        assertThat(captchaManager.verifyCaptcha("RESET", "user@example.com", "wrong")).isFalse();
        assertThat(captchaManager.verifyCaptcha("RESET", "user@example.com", newCode)).isTrue();
    }
}
