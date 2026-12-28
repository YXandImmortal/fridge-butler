package com.yx.fridgebutler.vo.admin;

import com.yx.fridgebutler.enums.AiProvider;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 全局配置视图。
 * <p>用于返回给管理端的当前配置信息，API 密钥仅返回是否已配置与脱敏值。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiConfigVO {
    /** AI 厂商 */
    private AiProvider provider;
    /** 厂商展示名称 */
    private String providerName;
    /** 当前模型名称 */
    private String model;
    /** API 基础地址 */
    private String baseUrl;
    /** 是否已配置 API 密钥 */
    private boolean hasApiKey;
    /** 脱敏后的 API 密钥 */
    private String apiKeyMasked;
    /** 当前是否为默认配置（该场景尚未保存自定义配置） */
    private boolean usingDefault;
}
