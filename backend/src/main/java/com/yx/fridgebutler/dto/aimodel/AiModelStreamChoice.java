package com.yx.fridgebutler.dto.aimodel;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/**
 * AI 模型流式响应中的选择项。
 */
@Data
public class AiModelStreamChoice {

    /**
     * 选择项索引
     */
    private Integer index;

    /**
     * 增量消息内容
     */
    private AiModelStreamDelta delta;

    /**
     * 生成结束原因
     */
    @JsonProperty("finish_reason")
    private String finishReason;
}
