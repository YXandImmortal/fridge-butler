package com.yx.fridgebutler.dto.item;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 物品图片识别请求 DTO。
 * <p>客户端压缩后的图片以 base64 形式随 JSON 提交，服务端不落盘，仅用于当次识别。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ItemImageRecognitionRequest {

    /**
     * 图片 base64 数据，可带 data URI 前缀（如 {@code data:image/jpeg;base64,xxx}）。
     */
    @NotBlank(message = "图片数据不能为空")
    @Size(max = 6_000_000, message = "图片过大，请压缩后重试")
    private String imageBase64;

    /**
     * 图片 MIME 类型，缺省为 image/jpeg；带 data URI 前缀时以前缀为准。
     */
    @Size(max = 50, message = "图片类型长度不能超过50")
    private String imageMimeType;

    /**
     * 冰箱 ID，可选，当前仅用于日志记录。
     */
    private Long fridgeId;

}
