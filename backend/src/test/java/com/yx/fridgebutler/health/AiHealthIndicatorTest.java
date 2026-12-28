package com.yx.fridgebutler.health;

import com.yx.fridgebutler.enums.AiScene;
import com.yx.fridgebutler.enums.AiProvider;
import com.yx.fridgebutler.repository.AiRequestLogRepository;
import com.yx.fridgebutler.service.AdminSystemService;
import com.yx.fridgebutler.service.AiConfigService;
import com.yx.fridgebutler.vo.admin.AiConfigVO;
import com.yx.fridgebutler.vo.admin.SystemConfigVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * AI 服务健康检查单元测试。
 */
@ExtendWith(MockitoExtension.class)
class AiHealthIndicatorTest {

    @Mock
    private AdminSystemService adminSystemService;

    @Mock
    private AiConfigService aiConfigService;

    @Mock
    private AiRequestLogRepository aiRequestLogRepository;

    @Test
    void disabledWhenAiChatSwitchOff() {
        when(adminSystemService.getSystemConfig())
                .thenReturn(SystemConfigVO.builder().aiChatOpen(false).build());

        Health health = indicator().health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DISABLED);
        verifyNoInteractions(aiConfigService, aiRequestLogRepository);
    }

    @Test
    void disabledWhenApiKeyMissing() {
        when(adminSystemService.getSystemConfig())
                .thenReturn(SystemConfigVO.builder().aiChatOpen(true).build());
        when(aiConfigService.getConfig(AiScene.CHAT)).thenReturn(AiConfigVO.builder()
                .provider(AiProvider.DEEPSEEK)
                .model("deepseek-v4-pro")
                .hasApiKey(false)
                .apiKeyMasked("")
                .build());

        Health health = indicator().health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DISABLED);
        verifyNoInteractions(aiRequestLogRepository);
    }

    @Test
    void disabledWhenModelBlank() {
        when(adminSystemService.getSystemConfig())
                .thenReturn(SystemConfigVO.builder().aiChatOpen(true).build());
        when(aiConfigService.getConfig(AiScene.CHAT)).thenReturn(AiConfigVO.builder()
                .provider(AiProvider.DEEPSEEK)
                .model("  ")
                .hasApiKey(true)
                .apiKeyMasked("sk-***")
                .build());

        Health health = indicator().health();

        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DISABLED);
        verifyNoInteractions(aiRequestLogRepository);
    }

    @Test
    void insufficientSamplesReturnsUnknown() {
        stubConfiguredAi();
        when(aiRequestLogRepository.summarizeSince(any(Instant.class)))
                .thenReturn(List.<Object[]>of(new Object[]{3L, 3L, 0L}));

        Health health = indicator().health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.UNKNOWN);
        assertThat(metrics(health)).containsEntry("sampleCount", 3L)
                .containsEntry("successRatePercent", 100.0)
                .containsEntry("configured", true)
                .containsEntry("provider", "DEEPSEEK")
                .containsEntry("model", "deepseek-v4-pro");
        assertThat(metrics(health)).doesNotContainKeys("apiKey", "apiKeyMasked");
    }

    @Test
    void highSuccessRateReturnsOk() {
        stubConfiguredAi();
        when(aiRequestLogRepository.summarizeSince(any(Instant.class)))
                .thenReturn(List.<Object[]>of(new Object[]{20L, 19L, 1L}));

        Health health = indicator().health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.OK);
    }

    @Test
    void mediumSuccessRateReturnsWarn() {
        stubConfiguredAi();
        when(aiRequestLogRepository.summarizeSince(any(Instant.class)))
                .thenReturn(List.<Object[]>of(new Object[]{20L, 16L, 4L}));

        Health health = indicator().health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.WARN);
    }

    @Test
    void lowSuccessRateReturnsDown() {
        stubConfiguredAi();
        when(aiRequestLogRepository.summarizeSince(any(Instant.class)))
                .thenReturn(List.<Object[]>of(new Object[]{10L, 6L, 4L}));

        Health health = indicator().health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DOWN);
        assertThat(health.getDetails().get(HealthCheckSupport.MESSAGE).toString()).contains("60.0%");
    }

    @Test
    void repositoryFailureReturnsDown() {
        stubConfiguredAi();
        when(aiRequestLogRepository.summarizeSince(any(Instant.class)))
                .thenThrow(new IllegalStateException("db error"));

        Health health = indicator().health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails().get(HealthCheckSupport.MESSAGE)).isEqualTo("AI 健康检查异常");
    }

    private AiHealthIndicator indicator() {
        return new AiHealthIndicator(adminSystemService, aiConfigService, aiRequestLogRepository,
                24, 5, 90, 70);
    }

    private void stubConfiguredAi() {
        when(adminSystemService.getSystemConfig())
                .thenReturn(SystemConfigVO.builder().aiChatOpen(true).build());
        when(aiConfigService.getConfig(AiScene.CHAT)).thenReturn(AiConfigVO.builder()
                .provider(AiProvider.DEEPSEEK)
                .model("deepseek-v4-pro")
                .hasApiKey(true)
                .apiKeyMasked("sk-***")
                .build());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> metrics(Health health) {
        return (Map<String, Object>) health.getDetails().get(HealthCheckSupport.METRICS);
    }
}
