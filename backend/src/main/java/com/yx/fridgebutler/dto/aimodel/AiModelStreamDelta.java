package com.yx.fridgebutler.dto.aimodel;

import lombok.Data;

/**
 * AI 模型流式响应中的增量消息内容。
 */
@Data
public class AiModelStreamDelta {

    /**
     * 消息角色（流式首包可能包含）
     */
    private String role;

    /**
     * 文本增量内容
     */
    private String content;
}
