package com.yx.fridgebutler.dto.aimodel;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * AI 模型对话消息体。
 * <p>兼容 OpenAI 格式，支持 system、user、assistant 三种角色。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiModelChatMessage {

    /**
     * 消息角色：system（系统提示）、user（用户输入）、assistant（模型回复）
     */
    private String role;

    /**
     * 消息内容
     */
    private String content;

    /**
     * 多模态内容片段。
     * <p>设置后序列化请求时会覆盖 {@link #content}，转换为 OpenAI 兼容的 content 数组，
     * 用于图片识别等视觉场景；未设置时保持纯文本消息。</p>
     */
    @JsonIgnore
    private List<AiModelChatContentPart> parts;
}
