package com.yx.fridgebutler.enums;

import lombok.Getter;

/**
 * AI 使用场景。
 * <p>每个场景独立保存厂商、模型与 API 密钥，互不影响；
 * 未单独配置时按各自的默认配置回退。</p>
 */
@Getter
public enum AiScene {

    /**
     * 对话与文本生成：聊天、物品推荐、采购助手、每日贴士、容量估算等。
     */
    CHAT("对话", "ai.chat_config"),

    /**
     * 视觉识别：图片识别等需要图片输入的能力。
     */
    VISION("视觉识别", "ai.vision_config");

    /**
     * 场景展示名称
     */
    private final String displayName;

    /**
     * 场景配置在 sys_config 中的配置键
     */
    private final String configKey;

    AiScene(String displayName, String configKey) {
        this.displayName = displayName;
        this.configKey = configKey;
    }
}
