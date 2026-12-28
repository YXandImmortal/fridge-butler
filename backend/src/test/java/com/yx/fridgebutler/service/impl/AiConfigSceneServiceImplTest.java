package com.yx.fridgebutler.service.impl;

import cn.hutool.json.JSONUtil;
import com.yx.fridgebutler.dto.admin.AiConfigUpdateRequest;
import com.yx.fridgebutler.dto.ai.AiRuntimeConfig;
import com.yx.fridgebutler.dto.ai.AiStoredConfig;
import com.yx.fridgebutler.entity.SysConfig;
import com.yx.fridgebutler.enums.AiProvider;
import com.yx.fridgebutler.enums.AiScene;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysConfigRepository;
import com.yx.fridgebutler.security.AiApiKeyCipher;
import com.yx.fridgebutler.vo.admin.AiConfigVO;
import com.yx.fridgebutler.vo.admin.AiProviderVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI 配置场景化测试：对话与视觉识别分别存取、视觉默认模型与密钥复用。
 */
@ExtendWith(MockitoExtension.class)
class AiConfigSceneServiceImplTest {

    private static final String CHAT_KEY = "ai.chat_config";
    private static final String VISION_KEY = "ai.vision_config";
    private static final String LEGACY_KEY = "ai.global_config";

    /** 按配置键存放的已保存配置，模拟 sys_config */
    private final Map<String, SysConfig> configs = new HashMap<>();

    @Mock
    private SysConfigRepository sysConfigRepository;

    @Mock
    private AiApiKeyCipher apiKeyCipher;

    @InjectMocks
    private AiConfigServiceImpl aiConfigService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", "");
        ReflectionTestUtils.setField(aiConfigService, "legacyBaseUrl", "https://api.deepseek.com");
        ReflectionTestUtils.setField(aiConfigService, "legacyModel", "deepseek-v4-pro");
        ReflectionTestUtils.setField(aiConfigService, "defaultTemperature", 0.7);
        ReflectionTestUtils.setField(aiConfigService, "defaultMaxTokens", 4096);
        ReflectionTestUtils.setField(aiConfigService, "dashscopeApiKey", "");
        ReflectionTestUtils.setField(aiConfigService, "qwenBaseUrl", "");
        ReflectionTestUtils.setField(aiConfigService, "deepseekBaseUrlOverride", "");
        ReflectionTestUtils.setField(aiConfigService, "openaiBaseUrl", "");
        configs.clear();
        // 场景键与历史键共用一个按键返回的桩，兼容"先读场景键、再回退历史键"的读取顺序
        lenient().when(sysConfigRepository.findByConfigKey(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(configs.get(invocation.getArgument(0, String.class))));
    }

    @Test
    void visionFallsBackToDefaultQwenModelWithoutStoredConfig() {
        AiConfigVO result = aiConfigService.getConfig(AiScene.VISION);

        assertThat(result.getProvider()).isEqualTo(AiProvider.QWEN);
        assertThat(result.getModel()).isEqualTo("qwen3.8-flash");
        assertThat(result.getBaseUrl()).isEqualTo(AiProvider.QWEN.getBaseUrl());
        assertThat(result.isUsingDefault()).isTrue();
        assertThat(result.isHasApiKey()).isFalse();
        assertThat(result.getApiKeyMasked()).isEmpty();
    }

    @Test
    void visionDefaultReusesChatKeyWhenSameProvider() {
        configs.put(CHAT_KEY, configEntity(CHAT_KEY, stored(AiProvider.QWEN, "qwen3.7-plus", "chat-encrypted", "****cret")));
        when(apiKeyCipher.decrypt("chat-encrypted")).thenReturn("sk-qwen-1234");

        AiConfigVO view = aiConfigService.getConfig(AiScene.VISION);
        AiRuntimeConfig runtime = aiConfigService.getRuntimeConfig(AiScene.VISION);

        assertThat(view.isHasApiKey()).isTrue();
        assertThat(view.getApiKeyMasked()).isEqualTo("****cret");
        assertThat(view.isUsingDefault()).isTrue();
        assertThat(runtime.getProvider()).isEqualTo(AiProvider.QWEN);
        assertThat(runtime.getModel()).isEqualTo("qwen3.8-flash");
        assertThat(runtime.getApiKey()).isEqualTo("sk-qwen-1234");
    }

    @Test
    void visionDefaultRejectsWhenNoKeyAvailable() {
        assertThatThrownBy(() -> aiConfigService.getRuntimeConfig(AiScene.VISION))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("尚未配置视觉识别模型的 API 密钥").getMessage());
    }

    @Test
    void visionStoredConfigOverridesDefault() {
        configs.put(VISION_KEY, configEntity(VISION_KEY, stored(AiProvider.OPENAI, "gpt-6-luna", "vision-encrypted", "****9999")));
        when(apiKeyCipher.decrypt("vision-encrypted")).thenReturn("sk-openai-9999");

        AiConfigVO view = aiConfigService.getConfig(AiScene.VISION);
        AiRuntimeConfig runtime = aiConfigService.getRuntimeConfig(AiScene.VISION);

        assertThat(view.isUsingDefault()).isFalse();
        assertThat(view.getProvider()).isEqualTo(AiProvider.OPENAI);
        assertThat(runtime.getModel()).isEqualTo("gpt-6-luna");
        assertThat(runtime.getApiKey()).isEqualTo("sk-openai-9999");
    }

    @Test
    void chatPrefersSceneConfigOverLegacyGlobal() {
        configs.put(CHAT_KEY, configEntity(CHAT_KEY, stored(AiProvider.QWEN, "qwen3.7-plus", "chat-encrypted", "****cret")));
        configs.put(LEGACY_KEY, configEntity(LEGACY_KEY, stored(AiProvider.DEEPSEEK, "deepseek-flash", "legacy-encrypted", "****1234")));

        AiConfigVO view = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(view.getProvider()).isEqualTo(AiProvider.QWEN);
        assertThat(view.getModel()).isEqualTo("qwen3.7-plus");
        assertThat(view.isUsingDefault()).isFalse();
    }

    @Test
    void chatFallsBackToLegacyGlobalWhenSceneConfigMissing() {
        configs.put(LEGACY_KEY, configEntity(LEGACY_KEY, stored(AiProvider.DEEPSEEK, "deepseek-flash", "legacy-encrypted", "****1234")));

        AiConfigVO view = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(view.getProvider()).isEqualTo(AiProvider.DEEPSEEK);
        assertThat(view.getModel()).isEqualTo("deepseek-flash");
        assertThat(view.isUsingDefault()).isFalse();
    }

    @Test
    void chatFallsBackToLegacyDefaultsWhenNothingStored() {
        AiConfigVO view = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(view.getProvider()).isEqualTo(AiProvider.DEEPSEEK);
        assertThat(view.getModel()).isEqualTo("deepseek-v4-pro");
        assertThat(view.isUsingDefault()).isTrue();
        assertThat(view.isHasApiKey()).isFalse();
    }

    @Test
    void updatingVisionWritesSceneKey() {
        when(apiKeyCipher.encrypt("sk-qwen-vision")).thenReturn("vision-encrypted");

        AiConfigVO result = aiConfigService.updateConfig(AiScene.VISION,
                updateRequest(AiProvider.QWEN, "qwen3.8-flash", "sk-qwen-vision"));

        assertThat(result.getModel()).isEqualTo("qwen3.8-flash");
        assertThat(result.isUsingDefault()).isFalse();
        ArgumentCaptor<SysConfig> captor = ArgumentCaptor.forClass(SysConfig.class);
        verify(sysConfigRepository).save(captor.capture());
        assertThat(captor.getValue().getConfigKey()).isEqualTo(VISION_KEY);
        assertThat(captor.getValue().getConfigValue())
                .contains("vision-encrypted")
                .doesNotContain("sk-qwen-vision");
    }

    @Test
    void updatingVisionWithoutKeyRequiresInheritableChatKey() {
        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.VISION,
                updateRequest(AiProvider.QWEN, "qwen3.8-flash", "")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("请填写通义千问的 API 密钥").getMessage());
        verify(sysConfigRepository, never()).save(any());
    }

    @Test
    void updatingChatKeepsLegacyRowUntouched() {
        SysConfig legacy = configEntity(LEGACY_KEY, stored(AiProvider.DEEPSEEK, "deepseek-flash", "legacy-encrypted", "****1234"));
        String legacyValue = legacy.getConfigValue();
        configs.put(LEGACY_KEY, legacy);

        AiConfigVO result = aiConfigService.updateConfig(AiScene.CHAT,
                updateRequest(AiProvider.DEEPSEEK, "deepseek-flash", ""));

        assertThat(result.isHasApiKey()).isTrue();
        ArgumentCaptor<SysConfig> captor = ArgumentCaptor.forClass(SysConfig.class);
        verify(sysConfigRepository).save(captor.capture());
        assertThat(captor.getValue().getConfigKey()).isEqualTo(CHAT_KEY);
        assertThat(captor.getValue().getConfigValue()).contains("legacy-encrypted");
        assertThat(legacy.getConfigValue()).isEqualTo(legacyValue);
        assertThat(legacy.getConfigKey()).isEqualTo(LEGACY_KEY);
    }

    @Test
    void visionDefaultFallsBackToDashScopeEnvKey() {
        ReflectionTestUtils.setField(aiConfigService, "dashscopeApiKey", "  sk-dashscope-1234  ");

        AiConfigVO view = aiConfigService.getConfig(AiScene.VISION);
        AiRuntimeConfig runtime = aiConfigService.getRuntimeConfig(AiScene.VISION);

        assertThat(view.isHasApiKey()).isTrue();
        assertThat(view.getApiKeyMasked()).isEqualTo("****1234");
        assertThat(view.isUsingDefault()).isTrue();
        assertThat(runtime.getProvider()).isEqualTo(AiProvider.QWEN);
        assertThat(runtime.getModel()).isEqualTo("qwen3.8-flash");
        assertThat(runtime.getApiKey()).isEqualTo("sk-dashscope-1234");
    }

    @Test
    void storedKeyWinsOverDashScopeEnvKey() {
        ReflectionTestUtils.setField(aiConfigService, "dashscopeApiKey", "sk-dashscope-1234");
        configs.put(VISION_KEY, configEntity(VISION_KEY,
                stored(AiProvider.QWEN, "qwen3.8-flash", "vision-encrypted", "****9999")));
        when(apiKeyCipher.decrypt("vision-encrypted")).thenReturn("sk-vision-9999");

        AiRuntimeConfig runtime = aiConfigService.getRuntimeConfig(AiScene.VISION);

        assertThat(runtime.getApiKey()).isEqualTo("sk-vision-9999");
    }

    @Test
    void chatSlotCanSaveQwenWithoutKeyWhenEnvKeyConfigured() {
        ReflectionTestUtils.setField(aiConfigService, "dashscopeApiKey", "sk-dashscope-1234");

        AiConfigVO result = aiConfigService.updateConfig(AiScene.CHAT,
                updateRequest(AiProvider.QWEN, "qwen3.7-plus", ""));

        assertThat(result.getProvider()).isEqualTo(AiProvider.QWEN);
        assertThat(result.isHasApiKey()).isTrue();
        assertThat(result.getApiKeyMasked()).isEqualTo("****1234");
        verify(sysConfigRepository).save(any());
    }
    @Test
    void baseUrlOverrideAppliesToViewRuntimeAndProviderList() {
        ReflectionTestUtils.setField(aiConfigService, "qwenBaseUrl",
                "  https://dashscope-intl.aliyuncs.com/compatible-mode/v1/  ");
        ReflectionTestUtils.setField(aiConfigService, "dashscopeApiKey", "sk-dashscope-1234");

        AiConfigVO view = aiConfigService.getConfig(AiScene.VISION);
        AiRuntimeConfig runtime = aiConfigService.getRuntimeConfig(AiScene.VISION);
        List<AiProviderVO> providers = aiConfigService.listProviders();

        assertThat(view.getBaseUrl()).isEqualTo("https://dashscope-intl.aliyuncs.com/compatible-mode/v1");
        assertThat(runtime.getBaseUrl()).isEqualTo("https://dashscope-intl.aliyuncs.com/compatible-mode/v1");
        assertThat(providers).filteredOn(vo -> vo.getProvider() == AiProvider.QWEN)
                .singleElement()
                .satisfies(vo -> assertThat(vo.getBaseUrl())
                        .isEqualTo("https://dashscope-intl.aliyuncs.com/compatible-mode/v1"));
    }

    @Test
    void blankBaseUrlOverrideFallsBackToProviderDefault() {
        ReflectionTestUtils.setField(aiConfigService, "qwenBaseUrl", "   ");

        AiConfigVO view = aiConfigService.getConfig(AiScene.VISION);

        assertThat(view.getBaseUrl()).isEqualTo(AiProvider.QWEN.getBaseUrl());
    }

    @Test
    void deepSeekOverrideWinsOverLegacyBaseUrl() {
        ReflectionTestUtils.setField(aiConfigService, "deepseekBaseUrlOverride", "https://proxy.example.com/v1/");

        AiConfigVO view = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(view.getBaseUrl()).isEqualTo("https://proxy.example.com/v1");
    }
    @Test
    void providersExposeVisionCapability() {
        List<AiProviderVO> providers = aiConfigService.listProviders();

        assertThat(providers).allSatisfy(vo ->
                assertThat(vo.isVisionCapable()).isEqualTo(vo.getProvider().isVisionCapable()));
        assertThat(providers).filteredOn(AiProviderVO::isVisionCapable)
                .extracting(AiProviderVO::getProvider)
                .containsExactlyInAnyOrder(AiProvider.QWEN, AiProvider.OPENAI);
    }

    private AiStoredConfig stored(AiProvider provider, String model, String ciphertext, String masked) {
        return AiStoredConfig.builder()
                .provider(provider)
                .model(model)
                .apiKeyCiphertext(ciphertext)
                .apiKeyMasked(masked)
                .build();
    }

    private SysConfig configEntity(String configKey, AiStoredConfig storedConfig) {
        SysConfig entity = new SysConfig();
        entity.setConfigKey(configKey);
        entity.setConfigValue(JSONUtil.toJsonStr(storedConfig));
        return entity;
    }

    private AiConfigUpdateRequest updateRequest(AiProvider provider, String model, String apiKey) {
        AiConfigUpdateRequest request = new AiConfigUpdateRequest();
        request.setProvider(provider);
        request.setModel(model);
        request.setApiKey(apiKey);
        return request;
    }
}
