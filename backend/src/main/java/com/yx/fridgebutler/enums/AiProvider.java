package com.yx.fridgebutler.enums;

import lombok.Getter;

import java.util.List;

/**
 * AI 模型厂商枚举。
 * <p>定义系统支持的厂商展示名、OpenAI 兼容 API 基础地址及预设模型列表。</p>
 */
@Getter
public enum AiProvider {
    /** DeepSeek 官方 API */
    DEEPSEEK("DeepSeek", "https://api.deepseek.com",
            List.of("deepseek-v4-pro", "deepseek-flash"), false),
    /** 通义千问（阿里云百炼 OpenAI 兼容模式） */
    QWEN("通义千问", "https://dashscope.aliyuncs.com/compatible-mode/v1",
            List.of("qwen3.7-plus", "qwen3.8-max", "qwen3.8-flash"), true),
    /** OpenAI 官方 API */
    OPENAI("OpenAI", "https://api.openai.com/v1",
            List.of("gpt-6-luna", "gpt-6.1-sol", "gpt-6-astra"), true);

    /** 厂商展示名称 */
    private final String displayName;
    /** API 基础地址 */
    private final String baseUrl;
    /** 预设模型列表 */
    private final List<String> models;

    /** 厂商是否提供支持图片输入的模型，用于视觉识别场景的提示与筛选 */
    private final boolean visionCapable;

    AiProvider(String displayName, String baseUrl, List<String> models, boolean visionCapable) {
        this.displayName = displayName;
        this.baseUrl = baseUrl;
        this.models = models;
        this.visionCapable = visionCapable;
    }

    /**
     * 获取当前厂商的默认模型（预设列表第一项）。
     *
     * @return 默认模型 ID
     */
    public String getDefaultModel() {
        return models.getFirst();
    }
}
