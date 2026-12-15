package com.yx.fridgebutler.dto.ai;

import com.yx.fridgebutler.enums.AiProvider;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 全局配置持久化模型。
 * <p>序列化后保存到 {@code sys_config}，包含厂商、模型、加密后的 API 密钥与脱敏展示值。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiStoredConfig {
    /** AI 厂商 */
    private AiProvider provider;
    /** 模型名称 */
    private String model;
    /** API 密钥密文（AES-GCM 加密，可为空表示依赖历史配置回退） */
    private String apiKeyCiphertext;
    /** 脱敏后的 API 密钥（仅用于展示） */
    private String apiKeyMasked;
}
