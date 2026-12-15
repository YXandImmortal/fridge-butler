package com.yx.fridgebutler.dto.ai;

import com.yx.fridgebutler.enums.AiProvider;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 模型调用运行时配置。
 * <p>由配置服务解析生成，包含当前生效的厂商、基础地址、模型、明文 API 密钥及采样参数快照，仅供服务端调用使用。</p>
 */
@Getter
@AllArgsConstructor
public class AiRuntimeConfig {
    /** AI 厂商 */
    private AiProvider provider;
    /** API 基础地址 */
    private String baseUrl;
    /** 模型名称 */
    private String model;
    /** 明文 API 密钥（仅服务端内存使用，不可输出到日志或响应） */
    private String apiKey;
    /** 采样温度 */
    private Double temperature;
    /** 最大输出 token 数 */
    private Integer maxTokens;
}
