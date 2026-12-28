package com.yx.fridgebutler.dto.aimodel;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import com.yx.fridgebutler.enums.AiScene;

import java.util.List;
import java.util.Map;

/**
 * AI 模型对话请求体。
 * <p>兼容 OpenAI /chat/completions 接口格式，支持部分厂商特有参数如 thinking、reasoning_effort，由服务端按当前厂商裁剪。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AiModelChatRequest {

    /**
     * 模型名称，例如当前厂商提供的预设或自定义模型 ID
     */
    private String model;

    /**
     * 对话消息列表
     */
    private List<AiModelChatMessage> messages;

    /**
     * 采样温度，控制输出的随机性，范围 0~2，默认 0.7
     */
    private Double temperature;

    /**
     * 最大生成 token 数
     */
    @JsonProperty("max_tokens")
    private Integer maxTokens;

    /**
     * 是否流式输出
     */
    private Boolean stream;

    /**
     * 思考模式配置（部分厂商特有）。
     * <p>例如 {"type": "enabled"} 表示启用思考过程。</p>
     */
    private Map<String, Object> thinking;

    /**
     * 推理努力程度（部分厂商特有）：low、medium、high
     */
    @JsonProperty("reasoning_effort")
    private String reasoningEffort;

    /**
     * 替代 temperature 的核采样参数
     */
    @JsonProperty("top_p")
    private Double topP;

    /**
     * 强制指定输出格式（OpenAI 兼容，如 {"type": "json_object"}）。
     * <p>设置后模型将强制返回合法 JSON，可极大降低输出格式失控的概率。</p>
     */
    @JsonProperty("response_format")
    private Map<String, String> responseFormat;

    /**
     * 停止生成的标识序列，最多 4 个
     */
    private List<String> stop;

    /**
     * 使用场景，决定取哪一组 AI 配置；为空时按对话场景处理。
     * <p>仅用于服务端选择配置，不参与请求体序列化。</p>
     */
    @JsonIgnore
    private AiScene scene;
}
