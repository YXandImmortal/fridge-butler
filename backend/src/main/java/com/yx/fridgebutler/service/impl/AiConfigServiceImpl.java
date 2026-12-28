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
import com.yx.fridgebutler.service.AiConfigService;
import com.yx.fridgebutler.vo.admin.AiConfigVO;
import com.yx.fridgebutler.vo.admin.AiProviderVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * AI 配置服务实现。
 * <p>对话与视觉识别两个场景各自保存厂商、模型与 API 密钥：
 * 对话场景优先读取 {@code ai.chat_config}，缺失时回退历史 {@code ai.global_config} 与 {@code deepseek.*} 配置；
 * 视觉识别场景优先读取 {@code ai.vision_config}，缺失时使用默认的通义千问视觉模型，
 * 未单独保存密钥时可复用同厂商的对话场景密钥。</p>
 */
@Slf4j
@Service
public class AiConfigServiceImpl implements AiConfigService {

    /** 历史全局配置键，仅用于对话场景回退 */
    private static final String KEY_LEGACY_GLOBAL_CONFIG = "ai.global_config";

    /** 视觉识别场景的默认厂商 */
    private static final AiProvider DEFAULT_VISION_PROVIDER = AiProvider.QWEN;

    /** 视觉识别场景的默认模型 */
    private static final String DEFAULT_VISION_MODEL = "qwen3.8-flash";

    /** 系统配置仓储 */
    @Autowired
    private SysConfigRepository sysConfigRepository;

    /** API 密钥加解密组件 */
    @Autowired
    private AiApiKeyCipher apiKeyCipher;

    /** 历史配置项 deepseek.api-key，仅用于未保存场景配置时的 DeepSeek 回退 */
    @Value("${deepseek.api-key:}")
    private String legacyApiKey;

    /** 历史配置项 deepseek.base-url，作为 DeepSeek 回退的基础地址 */
    @Value("${deepseek.base-url:https://api.deepseek.com}")
    private String legacyBaseUrl;

    /** 历史配置项 deepseek.model，作为 DeepSeek 回退的默认模型 */
    @Value("${deepseek.model:deepseek-v4-pro}")
    private String legacyModel;

    /** 通义千问（DashScope）API 密钥，场景选择千问且未保存密钥时回退 */
    @Value("${dashscope.api-key:}")
    private String dashscopeApiKey;

    /** 千问接口地址覆盖，留空使用枚举默认地址 */
    @Value("${ai.providers.qwen.base-url:}")
    private String qwenBaseUrl;

    /** DeepSeek 接口地址覆盖，留空使用枚举默认地址 */
    @Value("${ai.providers.deepseek.base-url:}")
    private String deepseekBaseUrlOverride;

    /** OpenAI 接口地址覆盖，留空使用枚举默认地址 */
    @Value("${ai.providers.openai.base-url:}")
    private String openaiBaseUrl;

    /** 全局默认采样温度（所有厂商与场景共用），未配置时使用 0.7 */
    @Value("${ai.model.temperature:0.7}")
    private Double defaultTemperature;

    /** 全局默认最大输出 token 数（所有厂商与场景共用），未配置时使用 4096 */
    @Value("${ai.model.max-tokens:4096}")
    private Integer defaultMaxTokens;

    /** {@inheritDoc} */
    @Override
    public List<AiProviderVO> listProviders() {
        return Arrays.stream(AiProvider.values())
                .map(provider -> AiProviderVO.builder()
                        .provider(provider)
                        .providerName(provider.getDisplayName())
                        .baseUrl(resolveBaseUrl(provider))
                        .models(provider.getModels())
                        .visionCapable(provider.isVisionCapable())
                        .build())
                .toList();
    }

    /** {@inheritDoc} */
    @Override
    public AiConfigVO getConfig(AiScene scene) {
        AiStoredConfig storedConfig = readStoredConfig(scene);
        if (storedConfig != null) {
            return toConfigVO(storedConfig, scene, false);
        }
        if (scene == AiScene.VISION) {
            return toConfigVO(defaultVisionStoredConfig(), scene, true);
        }
        return legacyConfigVO();
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiConfigVO updateConfig(AiScene scene, AiConfigUpdateRequest request) {
        if (request == null || request.getProvider() == null) {
            throw BusinessException.aiConfigError("请选择 AI 厂商");
        }
        if (request.getModel() == null || request.getModel().isBlank()) {
            throw BusinessException.aiConfigError("模型 ID 不能为空");
        }
        String model = request.getModel().trim();
        if (model.length() > 128) {
            throw BusinessException.aiConfigError("模型 ID 不能超过 128 个字符");
        }

        AiStoredConfig current = readStoredConfig(scene);
        AiProvider provider = request.getProvider();
        String newApiKey = request.getApiKey() != null ? request.getApiKey().trim() : "";
        boolean providerChanged = current != null && current.getProvider() != provider;
        if (providerChanged && newApiKey.isEmpty()) {
            throw BusinessException.aiConfigError("切换厂商时必须填写" + provider.getDisplayName() + "的 API 密钥");
        }

        String ciphertext = null;
        String masked = null;
        if (current != null && current.getProvider() == provider) {
            ciphertext = current.getApiKeyCiphertext();
            masked = current.getApiKeyMasked();
        }
        if (!newApiKey.isEmpty()) {
            if (newApiKey.length() > 512) {
                throw BusinessException.aiConfigError("API 密钥长度不能超过 512 个字符");
            }
            ciphertext = apiKeyCipher.encrypt(newApiKey);
            masked = AiApiKeyCipher.mask(newApiKey);
        }
        if (!hasText(ciphertext) && !hasFallbackKey(scene, provider)) {
            throw BusinessException.aiConfigError("请填写" + provider.getDisplayName() + "的 API 密钥");
        }

        AiStoredConfig updated = AiStoredConfig.builder()
                .provider(provider)
                .model(model)
                .apiKeyCiphertext(ciphertext)
                .apiKeyMasked(masked)
                .build();
        SysConfig configEntity = findConfigEntity(scene);
        if (configEntity == null) {
            configEntity = new SysConfig();
        }
        // 始终落到当前场景的配置键，避免误写到历史全局配置行
        configEntity.setConfigKey(scene.getConfigKey());
        configEntity.setConfigValue(JSONUtil.toJsonStr(updated));
        configEntity.setDescription(scene.getDisplayName() + "场景 AI 配置，API 密钥使用 AES-GCM 加密");
        configEntity.setUpdateTime(Instant.now());
        sysConfigRepository.save(configEntity);
        log.info("管理员更新{}场景 AI 配置，厂商：{}，模型：{}", scene.getDisplayName(), provider, model);
        return toConfigVO(updated, scene, false);
    }

    /** {@inheritDoc} */
    @Override
    public AiRuntimeConfig getRuntimeConfig(AiScene scene) {
        AiStoredConfig storedConfig = readStoredConfig(scene);
        if (storedConfig == null) {
            if (scene == AiScene.VISION) {
                AiStoredConfig visionDefault = defaultVisionStoredConfig();
                return new AiRuntimeConfig(visionDefault.getProvider(), resolveBaseUrl(visionDefault.getProvider()),
                        visionDefault.getModel(),
                        resolveApiKey(AiScene.VISION, visionDefault.getProvider(), null),
                        defaultTemperature, defaultMaxTokens);
            }
            requireLegacyApiKey();
            return new AiRuntimeConfig(AiProvider.DEEPSEEK, getLegacyBaseUrl(), getLegacyModel(),
                    legacyApiKey.trim(), defaultTemperature, defaultMaxTokens);
        }

        String apiKey = resolveApiKey(scene, storedConfig.getProvider(), storedConfig.getApiKeyCiphertext());
        return new AiRuntimeConfig(storedConfig.getProvider(), resolveBaseUrl(storedConfig.getProvider()),
                storedConfig.getModel().trim(), apiKey, defaultTemperature, defaultMaxTokens);
    }

    /**
     * 转换为配置视图，密钥来源按"自身密文 > 视觉复用对话密钥 > DeepSeek 历史密钥"判断。
     */
    private AiConfigVO toConfigVO(AiStoredConfig storedConfig, AiScene scene, boolean usingDefault) {
        boolean hasCiphertext = hasText(storedConfig.getApiKeyCiphertext());
        AiStoredConfig inherited = (!hasCiphertext && scene == AiScene.VISION)
                ? inheritableChatConfig(storedConfig.getProvider()) : null;
        String envApiKey = (!hasCiphertext && inherited == null)
                ? envApiKey(storedConfig.getProvider()) : null;
        boolean hasEnvFallback = hasText(envApiKey);
        String masked = hasCiphertext ? storedConfig.getApiKeyMasked()
                : inherited != null ? inherited.getApiKeyMasked()
                : hasEnvFallback ? AiApiKeyCipher.mask(envApiKey) : "";
        return AiConfigVO.builder()
                .provider(storedConfig.getProvider())
                .providerName(storedConfig.getProvider().getDisplayName())
                .model(storedConfig.getModel())
                .baseUrl(resolveBaseUrl(storedConfig.getProvider()))
                .hasApiKey(hasCiphertext || inherited != null || hasEnvFallback)
                .apiKeyMasked(masked != null ? masked : "")
                .usingDefault(usingDefault)
                .build();
    }

    /**
     * 对话场景尚未保存配置时的历史回退视图。
     */
    private AiConfigVO legacyConfigVO() {
        return AiConfigVO.builder()
                .provider(AiProvider.DEEPSEEK)
                .providerName(AiProvider.DEEPSEEK.getDisplayName())
                .model(getLegacyModel())
                .baseUrl(getLegacyBaseUrl())
                .hasApiKey(hasText(legacyApiKey))
                .apiKeyMasked(AiApiKeyCipher.mask(legacyApiKey))
                .usingDefault(true)
                .build();
    }

    /**
     * 视觉识别场景的默认配置（通义千问视觉模型）。
     */
    private AiStoredConfig defaultVisionStoredConfig() {
        return AiStoredConfig.builder()
                .provider(DEFAULT_VISION_PROVIDER)
                .model(DEFAULT_VISION_MODEL)
                .build();
    }

    /**
     * 查询指定场景已保存的配置；对话场景缺失时回退历史全局配置。
     */
    private AiStoredConfig readStoredConfig(AiScene scene) {
        AiStoredConfig storedConfig = readStoredConfig(findConfigEntity(scene));
        if (storedConfig != null || scene != AiScene.CHAT) {
            return storedConfig;
        }
        return readStoredConfig(sysConfigRepository.findByConfigKey(KEY_LEGACY_GLOBAL_CONFIG).orElse(null));
    }

    /**
     * 视觉场景可复用的对话场景配置：厂商一致且已保存密钥密文。
     */
    private AiStoredConfig inheritableChatConfig(AiProvider provider) {
        AiStoredConfig chatConfig = readStoredConfig(AiScene.CHAT);
        if (chatConfig != null && chatConfig.getProvider() == provider
                && hasText(chatConfig.getApiKeyCiphertext())) {
            return chatConfig;
        }
        return null;
    }

    /**
     * 判断场景在该厂商下是否存在可用的回退密钥。
     */
    private boolean hasFallbackKey(AiScene scene, AiProvider provider) {
        if (hasText(envApiKey(provider))) {
            return true;
        }
        return scene == AiScene.VISION && inheritableChatConfig(provider) != null;
    }

    /**
     * 各厂商可用的环境变量密钥：千问取 DASHSCOPE_API_KEY，DeepSeek 取历史 DEEPSEEK_API_KEY。
     *
     * @param provider 厂商
     * @return 环境变量中的密钥，未配置时返回 null
     */
    private String envApiKey(AiProvider provider) {
        if (provider == AiProvider.QWEN) {
            return dashscopeApiKey;
        }
        if (provider == AiProvider.DEEPSEEK) {
            return legacyApiKey;
        }
        return null;
    }

    /**
     * 解析场景运行时密钥：自身密文 > 视觉复用同厂商对话密钥 > 环境变量密钥（千问 / DeepSeek）。
     */
    private String resolveApiKey(AiScene scene, AiProvider provider, String ownCiphertext) {
        if (hasText(ownCiphertext)) {
            return apiKeyCipher.decrypt(ownCiphertext);
        }
        if (scene == AiScene.VISION) {
            AiStoredConfig inherited = inheritableChatConfig(provider);
            if (inherited != null) {
                return apiKeyCipher.decrypt(inherited.getApiKeyCiphertext());
            }
        }
        String envApiKey = envApiKey(provider);
        if (hasText(envApiKey)) {
            return envApiKey.trim();
        }
        throw BusinessException.aiConfigError(scene == AiScene.VISION
                ? "尚未配置视觉识别模型的 API 密钥"
                : "当前 AI 厂商未配置可用的 API 密钥");
    }

    private SysConfig findConfigEntity(AiScene scene) {
        return sysConfigRepository.findByConfigKey(scene.getConfigKey()).orElse(null);
    }

    private AiStoredConfig readStoredConfig(SysConfig configEntity) {
        if (configEntity == null || !hasText(configEntity.getConfigValue())) {
            return null;
        }
        try {
            AiStoredConfig storedConfig = JSONUtil.toBean(configEntity.getConfigValue(), AiStoredConfig.class);
            if (storedConfig == null || storedConfig.getProvider() == null
                    || !hasText(storedConfig.getModel()) || storedConfig.getModel().length() > 128) {
                throw BusinessException.aiConfigError("数据库中的 AI 配置不完整，请重新保存");
            }
            return storedConfig;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("解析 AI 配置失败，配置键：{}", configEntity.getConfigKey());
            throw BusinessException.aiConfigError("数据库中的 AI 配置格式错误，请重新保存");
        }
    }

    private String getLegacyModel() {
        return hasText(legacyModel) ? legacyModel.trim() : AiProvider.DEEPSEEK.getDefaultModel();
    }

    /**
     * 解析厂商接口地址：配置覆盖优先，其次枚举默认地址。
     *
     * @param provider 厂商
     * @return 实际使用的接口地址
     */
    private String resolveBaseUrl(AiProvider provider) {
        String override = baseUrlOverride(provider);
        return hasText(override) ? trimTrailingSlash(override.trim()) : provider.getBaseUrl();
    }

    private String baseUrlOverride(AiProvider provider) {
        if (provider == AiProvider.QWEN) {
            return qwenBaseUrl;
        }
        if (provider == AiProvider.DEEPSEEK) {
            return deepseekBaseUrlOverride;
        }
        return openaiBaseUrl;
    }

    private String trimTrailingSlash(String baseUrl) {
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private String getLegacyBaseUrl() {
        String override = baseUrlOverride(AiProvider.DEEPSEEK);
        if (hasText(override)) {
            return trimTrailingSlash(override.trim());
        }
        String baseUrl = hasText(legacyBaseUrl) ? legacyBaseUrl.trim() : AiProvider.DEEPSEEK.getBaseUrl();
        return trimTrailingSlash(baseUrl);
    }

    private void requireLegacyApiKey() {
        if (!hasText(legacyApiKey)) {
            throw BusinessException.aiConfigError("尚未配置 AI API 密钥，请联系超级管理员");
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
