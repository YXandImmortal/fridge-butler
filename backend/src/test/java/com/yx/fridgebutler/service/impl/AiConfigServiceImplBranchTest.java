package com.yx.fridgebutler.service.impl;

import cn.hutool.json.JSONUtil;
import com.yx.fridgebutler.enums.AiScene;
import com.yx.fridgebutler.dto.admin.AiConfigUpdateRequest;
import com.yx.fridgebutler.dto.ai.AiRuntimeConfig;
import com.yx.fridgebutler.dto.ai.AiStoredConfig;
import com.yx.fridgebutler.entity.SysConfig;
import com.yx.fridgebutler.enums.AiProvider;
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

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * AiConfigServiceImpl 分支、校验与异常路径补充测试。
 */
@ExtendWith(MockitoExtension.class)
class AiConfigServiceImplBranchTest {

    private static final String CONFIG_KEY = "ai.global_config";

    @Mock
    private SysConfigRepository sysConfigRepository;

    @Mock
    private AiApiKeyCipher apiKeyCipher;

    @InjectMocks
    private AiConfigServiceImpl aiConfigService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", "sk-legacy-1234");
        ReflectionTestUtils.setField(aiConfigService, "legacyBaseUrl", "https://api.deepseek.com");
        ReflectionTestUtils.setField(aiConfigService, "legacyModel", "deepseek-v4-pro");
        ReflectionTestUtils.setField(aiConfigService, "defaultTemperature", 0.7);
        ReflectionTestUtils.setField(aiConfigService, "defaultMaxTokens", 4096);
    }

    // ======================== listProviders ========================

    @Test
    void listProvidersReturnsAllProvidersWithMetadata() {
        List<AiProviderVO> result = aiConfigService.listProviders();

        assertThat(result).hasSize(AiProvider.values().length);
        assertThat(result).extracting(AiProviderVO::getProvider).containsExactly(AiProvider.values());
        for (AiProvider provider : AiProvider.values()) {
            AiProviderVO vo = result.stream()
                    .filter(item -> item.getProvider() == provider)
                    .findFirst()
                    .orElseThrow();
            assertThat(vo.getProviderName()).isEqualTo(provider.getDisplayName());
            assertThat(vo.getBaseUrl()).isEqualTo(provider.getBaseUrl());
            assertThat(vo.getModels()).containsExactlyElementsOf(provider.getModels());
        }
        verifyNoInteractions(sysConfigRepository, apiKeyCipher);
    }

    // ======================== getConfig ========================

    @Test
    void getConfigFallsBackToLegacyDefaultsAndTrimsBaseUrlWhenStoredMissing() {
        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", null);
        ReflectionTestUtils.setField(aiConfigService, "legacyModel", "   ");
        ReflectionTestUtils.setField(aiConfigService, "legacyBaseUrl", " https://custom.example.com/v1/ ");
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.empty());

        AiConfigVO result = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(result.getProvider()).isEqualTo(AiProvider.DEEPSEEK);
        assertThat(result.getProviderName()).isEqualTo("DeepSeek");
        assertThat(result.getModel()).isEqualTo(AiProvider.DEEPSEEK.getDefaultModel());
        assertThat(result.getBaseUrl()).isEqualTo("https://custom.example.com/v1");
        assertThat(result.isHasApiKey()).isFalse();
        assertThat(result.getApiKeyMasked()).isEmpty();
        verifyNoInteractions(apiKeyCipher);
    }

    @Test
    void getConfigUsesDefaultBaseUrlAndTrimsLegacyModel() {
        ReflectionTestUtils.setField(aiConfigService, "legacyModel", "  deepseek-chat  ");
        ReflectionTestUtils.setField(aiConfigService, "legacyBaseUrl", "   ");
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.empty());

        AiConfigVO result = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(result.getModel()).isEqualTo("deepseek-chat");
        assertThat(result.getBaseUrl()).isEqualTo(AiProvider.DEEPSEEK.getBaseUrl());
        assertThat(result.isHasApiKey()).isTrue();
        assertThat(result.getApiKeyMasked()).isEqualTo("****1234");
    }

    @Test
    void getConfigReturnsStoredCiphertextMetadata() {
        SysConfig entity = configEntity(storedConfig(AiProvider.OPENAI, "gpt-6-luna", "encrypted", "****1234"));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        AiConfigVO result = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(result.getProvider()).isEqualTo(AiProvider.OPENAI);
        assertThat(result.getProviderName()).isEqualTo("OpenAI");
        assertThat(result.getModel()).isEqualTo("gpt-6-luna");
        assertThat(result.getBaseUrl()).isEqualTo(AiProvider.OPENAI.getBaseUrl());
        assertThat(result.isHasApiKey()).isTrue();
        assertThat(result.getApiKeyMasked()).isEqualTo("****1234");
        verifyNoInteractions(apiKeyCipher);
    }

    @Test
    void getConfigReturnsEmptyMaskWhenStoredCiphertextHasNoMask() {
        SysConfig entity = configEntity(storedConfig(AiProvider.QWEN, "qwen3.7-plus", "encrypted", null));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        AiConfigVO result = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(result.isHasApiKey()).isTrue();
        assertThat(result.getApiKeyMasked()).isEmpty();
    }

    @Test
    void getConfigUsesLegacyMaskWhenStoredDeepSeekHasNoCiphertext() {
        SysConfig entity = configEntity(storedConfig(AiProvider.DEEPSEEK, "deepseek-flash", null, null));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        AiConfigVO result = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(result.getProvider()).isEqualTo(AiProvider.DEEPSEEK);
        assertThat(result.getModel()).isEqualTo("deepseek-flash");
        assertThat(result.isHasApiKey()).isTrue();
        assertThat(result.getApiKeyMasked()).isEqualTo("****1234");
    }

    @Test
    void getConfigOmitsKeyWhenStoredNonDeepSeekHasNoCiphertext() {
        SysConfig entity = configEntity(storedConfig(AiProvider.QWEN, "qwen3.7-plus", "  ", null));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        AiConfigVO result = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(result.getProvider()).isEqualTo(AiProvider.QWEN);
        assertThat(result.isHasApiKey()).isFalse();
        assertThat(result.getApiKeyMasked()).isEmpty();
    }

    @Test
    void getConfigOmitsKeyWhenStoredDeepSeekHasNoCiphertextAndLegacyBlank() {
        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", "   ");
        SysConfig entity = configEntity(storedConfig(AiProvider.DEEPSEEK, "deepseek-flash", null, null));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        AiConfigVO result = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(result.isHasApiKey()).isFalse();
        assertThat(result.getApiKeyMasked()).isEmpty();
    }

    @Test
    void getConfigTreatsNullOrBlankConfigValueAsMissingStoredConfig() {
        SysConfig entity = new SysConfig();
        entity.setConfigKey(CONFIG_KEY);
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        entity.setConfigValue(null);
        AiConfigVO nullValueResult = aiConfigService.getConfig(AiScene.CHAT);
        assertThat(nullValueResult.getProvider()).isEqualTo(AiProvider.DEEPSEEK);
        assertThat(nullValueResult.isHasApiKey()).isTrue();
        assertThat(nullValueResult.getApiKeyMasked()).isEqualTo("****1234");

        entity.setConfigValue("   ");
        AiConfigVO blankValueResult = aiConfigService.getConfig(AiScene.CHAT);
        assertThat(blankValueResult.getProvider()).isEqualTo(AiProvider.DEEPSEEK);
        assertThat(blankValueResult.isHasApiKey()).isTrue();
        verifyNoInteractions(apiKeyCipher);
    }

    @Test
    void getConfigThrowsIncompleteConfigForInvalidStoredFields() {
        SysConfig entity = new SysConfig();
        entity.setConfigKey(CONFIG_KEY);
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));
        String expectedMessage = BusinessException.aiConfigError("数据库中的 AI 配置不完整，请重新保存").getMessage();

        entity.setConfigValue("{\"model\":\"gpt-6-luna\"}");
        assertThatThrownBy(() -> aiConfigService.getConfig(AiScene.CHAT))
                .isInstanceOf(BusinessException.class)
                .hasMessage(expectedMessage);

        entity.setConfigValue("{\"provider\":\"DEEPSEEK\"}");
        assertThatThrownBy(() -> aiConfigService.getConfig(AiScene.CHAT))
                .isInstanceOf(BusinessException.class)
                .hasMessage(expectedMessage);

        entity.setConfigValue("{\"provider\":\"DEEPSEEK\",\"model\":\"   \"}");
        assertThatThrownBy(() -> aiConfigService.getConfig(AiScene.CHAT))
                .isInstanceOf(BusinessException.class)
                .hasMessage(expectedMessage);

        entity.setConfigValue(JSONUtil.toJsonStr(
                storedConfig(AiProvider.DEEPSEEK, "x".repeat(129), null, null)));
        assertThatThrownBy(() -> aiConfigService.getConfig(AiScene.CHAT))
                .isInstanceOf(BusinessException.class)
                .hasMessage(expectedMessage);
        verifyNoInteractions(apiKeyCipher);
    }

    @Test
    void getConfigThrowsFormatErrorForMalformedStoredJson() {
        SysConfig entity = new SysConfig();
        entity.setConfigKey(CONFIG_KEY);
        entity.setConfigValue("{not-valid-json");
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        assertThatThrownBy(() -> aiConfigService.getConfig(AiScene.CHAT))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("数据库中的 AI 配置格式错误，请重新保存").getMessage());
        verifyNoInteractions(apiKeyCipher);
    }

    @Test
    void getConfigAcceptsBoundary128CharStoredModel() {
        String model = "m".repeat(128);
        SysConfig entity = configEntity(storedConfig(AiProvider.QWEN, model, "encrypted", "****1234"));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        AiConfigVO result = aiConfigService.getConfig(AiScene.CHAT);

        assertThat(result.getProvider()).isEqualTo(AiProvider.QWEN);
        assertThat(result.getModel()).isEqualTo(model);
        assertThat(result.isHasApiKey()).isTrue();
    }

    // ======================== updateConfig 校验 ========================

    @Test
    void updateConfigRejectsNullRequestAndNullProvider() {
        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, null))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("请选择 AI 厂商").getMessage());

        AiConfigUpdateRequest requestWithoutProvider = new AiConfigUpdateRequest();
        requestWithoutProvider.setModel("qwen3.7-plus");
        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, requestWithoutProvider))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("请选择 AI 厂商").getMessage());
        verifyNoInteractions(sysConfigRepository, apiKeyCipher);
    }

    @Test
    void updateConfigRejectsNullBlankAndTooLongModel() {
        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.QWEN, null, "sk-new-key")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("模型 ID 不能为空").getMessage());

        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.QWEN, "   ", "sk-new-key")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("模型 ID 不能为空").getMessage());

        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.QWEN, "x".repeat(129), "sk-new-key")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("模型 ID 不能超过 128 个字符").getMessage());
        verifyNoInteractions(sysConfigRepository, apiKeyCipher);
    }

    @Test
    void updateConfigRejectsOverlongApiKey() {
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.QWEN, "qwen3.7-plus", "k".repeat(513))))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("API 密钥长度不能超过 512 个字符").getMessage());
        verify(apiKeyCipher, never()).encrypt(any());
        verify(sysConfigRepository, never()).save(any());
    }

    @Test
    void updateConfigRejectsProviderSwitchWithoutNewKey() {
        SysConfig entity = configEntity(storedConfig(AiProvider.QWEN, "qwen3.7-plus", "encrypted", "****1234"));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.OPENAI, "gpt-6-luna", "   ")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("切换厂商时必须填写OpenAI的 API 密钥").getMessage());
        verify(apiKeyCipher, never()).encrypt(any());
        verify(sysConfigRepository, never()).save(any());
    }

    @Test
    void updateConfigRejectsMissingKeyWithoutLegacyFallback() {
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.QWEN, "qwen3.7-plus", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("请填写通义千问的 API 密钥").getMessage());

        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", "   ");
        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.DEEPSEEK, "deepseek-flash", "")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("请填写DeepSeek的 API 密钥").getMessage());
        verify(apiKeyCipher, never()).encrypt(any());
        verify(sysConfigRepository, never()).save(any());
    }

    @Test
    void updateConfigRejectsSameProviderWithoutCiphertextAndWithoutLegacy() {
        SysConfig entity = configEntity(storedConfig(AiProvider.QWEN, "qwen3.7-plus", null, null));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.QWEN, "qwen3.7-plus", "")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("请填写通义千问的 API 密钥").getMessage());
        verify(apiKeyCipher, never()).encrypt(any());
        verify(sysConfigRepository, never()).save(any());
    }

    @Test
    void updateConfigRejectsSameProviderWhenCiphertextMissingAndDeepSeekLegacyBlank() {
        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", "");
        SysConfig entity = configEntity(storedConfig(AiProvider.DEEPSEEK, "deepseek-flash", null, null));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        assertThatThrownBy(() -> aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.DEEPSEEK, "deepseek-flash", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("请填写DeepSeek的 API 密钥").getMessage());
        verify(apiKeyCipher, never()).encrypt(any());
        verify(sysConfigRepository, never()).save(any());
    }

    // ======================== updateConfig 正常与边界 ========================

    @Test
    void updateConfigPreservesCiphertextWhenSameProviderAndBlankKey() {
        SysConfig entity = configEntity(storedConfig(AiProvider.QWEN, "qwen3.7-plus", "encrypted", "****cret"));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        AiConfigVO result = aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.QWEN, "qwen3.8-max", "   "));

        assertThat(result.getProvider()).isEqualTo(AiProvider.QWEN);
        assertThat(result.getModel()).isEqualTo("qwen3.8-max");
        assertThat(result.isHasApiKey()).isTrue();
        assertThat(result.getApiKeyMasked()).isEqualTo("****cret");
        verify(apiKeyCipher, never()).encrypt(any());
        ArgumentCaptor<SysConfig> captor = ArgumentCaptor.forClass(SysConfig.class);
        verify(sysConfigRepository).save(captor.capture());
        assertThat(captor.getValue().getConfigKey()).isEqualTo(AiScene.CHAT.getConfigKey());
        assertThat(captor.getValue().getConfigValue()).contains("encrypted");
        assertThat(captor.getValue().getUpdateTime()).isNotNull();
    }

    @Test
    void updateConfigAllowsDeepSeekLegacyFallbackWithoutStoredConfig() {
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.empty());

        AiConfigVO result = aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.DEEPSEEK, "  deepseek-flash  ", null));

        assertThat(result.getProvider()).isEqualTo(AiProvider.DEEPSEEK);
        assertThat(result.getProviderName()).isEqualTo("DeepSeek");
        assertThat(result.getModel()).isEqualTo("deepseek-flash");
        assertThat(result.getBaseUrl()).isEqualTo(AiProvider.DEEPSEEK.getBaseUrl());
        assertThat(result.isHasApiKey()).isTrue();
        assertThat(result.getApiKeyMasked()).isEqualTo("****1234");
        verify(apiKeyCipher, never()).encrypt(any());
        ArgumentCaptor<SysConfig> captor = ArgumentCaptor.forClass(SysConfig.class);
        verify(sysConfigRepository).save(captor.capture());
        SysConfig saved = captor.getValue();
        assertThat(saved.getConfigKey()).isEqualTo(AiScene.CHAT.getConfigKey());
        assertThat(saved.getDescription()).isNotBlank();
        assertThat(saved.getUpdateTime()).isNotNull();
        assertThat(saved.getConfigValue()).doesNotContain("sk-legacy-1234");
    }

    @Test
    void updateConfigSwitchesProviderWithNewKeyAndDoesNotReuseOldCiphertext() {
        SysConfig entity = configEntity(storedConfig(AiProvider.DEEPSEEK, "deepseek-v4-pro", "old-encrypted", "****1234"));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));
        when(apiKeyCipher.encrypt("sk-openai-5678")).thenReturn("new-encrypted");

        AiConfigVO result = aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.OPENAI, "gpt-6-luna", "  sk-openai-5678  "));

        assertThat(result.getProvider()).isEqualTo(AiProvider.OPENAI);
        assertThat(result.getModel()).isEqualTo("gpt-6-luna");
        assertThat(result.getBaseUrl()).isEqualTo(AiProvider.OPENAI.getBaseUrl());
        assertThat(result.isHasApiKey()).isTrue();
        assertThat(result.getApiKeyMasked()).isEqualTo("****5678");
        verify(apiKeyCipher).encrypt("sk-openai-5678");
        ArgumentCaptor<SysConfig> captor = ArgumentCaptor.forClass(SysConfig.class);
        verify(sysConfigRepository).save(captor.capture());
        assertThat(captor.getValue().getConfigValue())
                .contains("new-encrypted")
                .doesNotContain("old-encrypted")
                .doesNotContain("sk-openai-5678");
    }

    @Test
    void updateConfigAcceptsBoundaryModelAndApiKeyLengths() {
        String model = "m".repeat(128);
        String apiKey = "k".repeat(512);
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.empty());
        when(apiKeyCipher.encrypt(apiKey)).thenReturn("enc-boundary");

        AiConfigVO result = aiConfigService.updateConfig(AiScene.CHAT, 
                updateRequest(AiProvider.QWEN, "  " + model + "  ", apiKey));

        assertThat(result.getModel()).isEqualTo(model);
        assertThat(result.isHasApiKey()).isTrue();
        assertThat(result.getApiKeyMasked()).isEqualTo("****kkkk");
        verify(apiKeyCipher).encrypt(apiKey);
        ArgumentCaptor<SysConfig> captor = ArgumentCaptor.forClass(SysConfig.class);
        verify(sysConfigRepository).save(captor.capture());
        assertThat(captor.getValue().getConfigValue())
                .contains("enc-boundary")
                .doesNotContain(apiKey);
    }

    // ======================== getRuntimeConfig ========================

    @Test
    void getRuntimeConfigFallsBackToLegacyWhenStoredMissing() {
        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", "  sk-legacy-1234  ");
        ReflectionTestUtils.setField(aiConfigService, "legacyBaseUrl", "  https://legacy.example.com/v1/  ");
        ReflectionTestUtils.setField(aiConfigService, "legacyModel", "  deepseek-custom  ");
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.empty());

        AiRuntimeConfig result = aiConfigService.getRuntimeConfig(AiScene.CHAT);

        assertThat(result.getProvider()).isEqualTo(AiProvider.DEEPSEEK);
        assertThat(result.getBaseUrl()).isEqualTo("https://legacy.example.com/v1");
        assertThat(result.getModel()).isEqualTo("deepseek-custom");
        assertThat(result.getApiKey()).isEqualTo("sk-legacy-1234");
        assertThat(result.getTemperature()).isEqualTo(0.7);
        assertThat(result.getMaxTokens()).isEqualTo(4096);
        verifyNoInteractions(apiKeyCipher);
    }

    @Test
    void getRuntimeConfigRequiresLegacyApiKeyWhenStoredMissing() {
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.empty());
        String expectedMessage = BusinessException
                .aiConfigError("尚未配置 AI API 密钥，请联系超级管理员").getMessage();

        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", null);
        assertThatThrownBy(() -> aiConfigService.getRuntimeConfig(AiScene.CHAT))
                .isInstanceOf(BusinessException.class)
                .hasMessage(expectedMessage);

        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", "   ");
        assertThatThrownBy(() -> aiConfigService.getRuntimeConfig(AiScene.CHAT))
                .isInstanceOf(BusinessException.class)
                .hasMessage(expectedMessage);
        verifyNoInteractions(apiKeyCipher);
    }

    @Test
    void getRuntimeConfigUsesLegacyFallbackWhenStoredDeepSeekHasBlankCiphertext() {
        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", "  sk-legacy-1234  ");
        SysConfig entity = configEntity(storedConfig(AiProvider.DEEPSEEK, "  deepseek-flash  ", "   ", null));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        AiRuntimeConfig result = aiConfigService.getRuntimeConfig(AiScene.CHAT);

        assertThat(result.getProvider()).isEqualTo(AiProvider.DEEPSEEK);
        assertThat(result.getBaseUrl()).isEqualTo(AiProvider.DEEPSEEK.getBaseUrl());
        assertThat(result.getModel()).isEqualTo("deepseek-flash");
        assertThat(result.getApiKey()).isEqualTo("sk-legacy-1234");
        verifyNoInteractions(apiKeyCipher);
    }

    @Test
    void getRuntimeConfigThrowsWhenStoredDeepSeekHasNoKeyAndLegacyMissing() {
        ReflectionTestUtils.setField(aiConfigService, "legacyApiKey", "   ");
        SysConfig entity = configEntity(storedConfig(AiProvider.DEEPSEEK, "deepseek-flash", null, null));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        assertThatThrownBy(() -> aiConfigService.getRuntimeConfig(AiScene.CHAT))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("当前 AI 厂商未配置可用的 API 密钥").getMessage());
        verifyNoInteractions(apiKeyCipher);
    }

    @Test
    void getRuntimeConfigThrowsWhenStoredNonDeepSeekHasNoCiphertext() {
        SysConfig entity = configEntity(storedConfig(AiProvider.QWEN, "qwen3.7-plus", null, null));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));

        assertThatThrownBy(() -> aiConfigService.getRuntimeConfig(AiScene.CHAT))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiConfigError("当前 AI 厂商未配置可用的 API 密钥").getMessage());
        verifyNoInteractions(apiKeyCipher);
    }

    @Test
    void getRuntimeConfigDecryptsStoredKeyAndTrimsModel() {
        SysConfig entity = configEntity(storedConfig(AiProvider.OPENAI, "  gpt-6-luna  ", "encrypted-key", "****1234"));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));
        when(apiKeyCipher.decrypt("encrypted-key")).thenReturn("sk-openai-1234");

        AiRuntimeConfig result = aiConfigService.getRuntimeConfig(AiScene.CHAT);

        assertThat(result.getProvider()).isEqualTo(AiProvider.OPENAI);
        assertThat(result.getBaseUrl()).isEqualTo(AiProvider.OPENAI.getBaseUrl());
        assertThat(result.getModel()).isEqualTo("gpt-6-luna");
        assertThat(result.getApiKey()).isEqualTo("sk-openai-1234");
        assertThat(result.getTemperature()).isEqualTo(0.7);
        assertThat(result.getMaxTokens()).isEqualTo(4096);
        verify(apiKeyCipher).decrypt("encrypted-key");
    }

    @Test
    void getRuntimeConfigPropagatesDecryptFailureInsteadOfFallback() {
        SysConfig entity = configEntity(storedConfig(AiProvider.DEEPSEEK, "deepseek-flash", "bad-cipher", "****1234"));
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.of(entity));
        when(apiKeyCipher.decrypt("bad-cipher"))
                .thenThrow(BusinessException.aiConfigError("API 密钥解密失败，请检查 AI_CONFIG_SECRET 是否正确"));

        assertThatThrownBy(() -> aiConfigService.getRuntimeConfig(AiScene.CHAT))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException
                        .aiConfigError("API 密钥解密失败，请检查 AI_CONFIG_SECRET 是否正确").getMessage());
        verify(apiKeyCipher).decrypt("bad-cipher");
    }

    private AiStoredConfig storedConfig(AiProvider provider, String model, String ciphertext, String masked) {
        return AiStoredConfig.builder()
                .provider(provider)
                .model(model)
                .apiKeyCiphertext(ciphertext)
                .apiKeyMasked(masked)
                .build();
    }

    private SysConfig configEntity(AiStoredConfig storedConfig) {
        SysConfig entity = new SysConfig();
        entity.setConfigKey(CONFIG_KEY);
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
