package com.yx.fridgebutler.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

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

    @Test
    void staleCleanupTaskShouldNotRemoveRegeneratedCaptcha() throws Exception {
        CapturingScheduler scheduler = new CapturingScheduler();
        EmailCaptchaManager manager = new EmailCaptchaManager(scheduler);

        manager.generateCaptcha("RESET", "user@example.com");
        Runnable staleCleanup = scheduler.scheduledTasks.getFirst();

        manager.clearCaptcha("RESET", "user@example.com");
        Thread.sleep(2L);
        String newCode = manager.generateCaptcha("RESET", "user@example.com");
        staleCleanup.run();

        assertThat(manager.verifyCaptcha("RESET", "user@example.com", newCode)).isTrue();
    }

    @Test
    void destroyShutsDownCleanupScheduler() {
        ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
        EmailCaptchaManager manager = new EmailCaptchaManager(scheduler);

        manager.destroy();

        verify(scheduler).shutdownNow();
    }

    private static final class CapturingScheduler extends ScheduledThreadPoolExecutor {

        private final List<Runnable> scheduledTasks = new ArrayList<>();

        private CapturingScheduler() {
            super(1);
        }

        @Override
        public ScheduledFuture<?> schedule(Runnable command, long delay, TimeUnit unit) {
            scheduledTasks.add(command);
            return null;
        }

        @Override
        public ScheduledFuture<?> scheduleAtFixedRate(Runnable command, long initialDelay, long period, TimeUnit unit) {
            return null;
        }
    }
}
