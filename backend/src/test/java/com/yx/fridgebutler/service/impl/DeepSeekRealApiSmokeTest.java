package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.AiRestClientConfig;
import com.yx.fridgebutler.dto.ai.AiRuntimeConfig;
import com.yx.fridgebutler.dto.aimodel.AiModelChatMessage;
import com.yx.fridgebutler.dto.aimodel.AiModelChatRequest;
import com.yx.fridgebutler.enums.AiProvider;
import com.yx.fridgebutler.enums.AiRequestStatus;
import com.yx.fridgebutler.service.AiConfigService;
import com.yx.fridgebutler.service.AiRequestStatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 真实 DeepSeek API 冒烟测试。
 * 仅在显式开启并提供密钥时执行，默认构建不会访问外部服务或产生调用费用。
 */
@ExtendWith(MockitoExtension.class)
@EnabledIfSystemProperty(named = "deepseek.real.it.enabled", matches = "true")
@EnabledIfEnvironmentVariable(named = "DEEPSEEK_API_KEY", matches = ".+")
class DeepSeekRealApiSmokeTest {

    @Mock
    private AiConfigService aiConfigService;

    @Mock
    private AiRequestStatsService requestStatsService;

    private AiModelServiceImpl deepSeekService;
    private String model;

    @BeforeEach
    void setUp() {
        model = System.getenv().getOrDefault(
                "DEEPSEEK_TEST_MODEL", AiProvider.DEEPSEEK.getDefaultModel());
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(new AiRuntimeConfig(
                AiProvider.DEEPSEEK,
                AiProvider.DEEPSEEK.getBaseUrl(),
                model,
                System.getenv("DEEPSEEK_API_KEY"),
                0.1,
                64
        ));
        RestClient restClient = new AiRestClientConfig().aiRestClient(5000, 180000);
        deepSeekService = new AiModelServiceImpl();
        ReflectionTestUtils.setField(deepSeekService, "restClient", restClient);
        ReflectionTestUtils.setField(deepSeekService, "objectMapper", new ObjectMapper());
        ReflectionTestUtils.setField(deepSeekService, "aiConfigService", aiConfigService);
        ReflectionTestUtils.setField(deepSeekService, "requestStatsService", requestStatsService);
    }

    @Test
    void shouldCompleteShortRealChat() {
        String answer = deepSeekService.chat("请只回复“测试成功”四个字，不要输出其他内容。");

        assertThat(answer).isNotBlank();
        verify(requestStatsService).record(
                eq(AiProvider.DEEPSEEK), eq(model), eq(AiRequestStatus.SUCCESS), any(Instant.class));
    }

    @Test
    void shouldReadShortRealSseStream() {
        List<String> chunks = new ArrayList<>();
        AiModelChatRequest request = AiModelChatRequest.builder()
                .messages(List.of(AiModelChatMessage.builder()
                        .role("user")
                        .content("请只回复“你好”两个字，不要输出其他内容。")
                        .build()))
                .stream(true)
                .build();

        deepSeekService.chatStream(request, chunks::add);

        assertThat(chunks).isNotEmpty();
        assertThat(String.join("", chunks)).isNotBlank();
        verify(requestStatsService).record(
                eq(AiProvider.DEEPSEEK), eq(model), eq(AiRequestStatus.SUCCESS), any(Instant.class));
    }
}
