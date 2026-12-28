package com.yx.fridgebutler.dto.aimodel;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 多模态消息内容片段。
 * <p>用于图片识别等视觉场景，序列化后作为 OpenAI 兼容协议中 {@code content} 数组的元素：
 * 文本片段输出 {@code {"type":"text","text":"..."}}，
 * 图片片段输出 {@code {"type":"image_url","image_url":{"url":"..."}}}。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AiModelChatContentPart {

    /**
     * 片段类型：text 或 image_url
     */
    private String type;

    /**
     * 文本内容，type 为 text 时使用
     */
    private String text;

    /**
     * 图片地址，type 为 image_url 时使用
     */
    @JsonProperty("image_url")
    private ImageUrl imageUrl;

    /**
     * 图片地址载体。
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ImageUrl {

        /**
         * 图片地址，支持 data URI（如 {@code data:image/jpeg;base64,...}）或可公开访问的 URL
         */
        private String url;
    }

    /**
     * 构造文本片段。
     *
     * @param text 文本内容
     * @return 文本片段
     */
    public static AiModelChatContentPart ofText(String text) {
        return AiModelChatContentPart.builder()
                .type("text")
                .text(text)
                .build();
    }

    /**
     * 构造图片片段。
     *
     * @param url 图片地址
     * @return 图片片段
     */
    public static AiModelChatContentPart ofImage(String url) {
        return AiModelChatContentPart.builder()
                .type("image_url")
                .imageUrl(ImageUrl.builder().url(url).build())
                .build();
    }
}
