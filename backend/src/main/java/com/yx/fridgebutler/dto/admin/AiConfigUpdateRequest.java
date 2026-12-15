package com.yx.fridgebutler.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.yx.fridgebutler.enums.AiProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

/**
 * AI 全局配置更新请求。
 * <p>用于超级管理员更新 AI 厂商、模型与 API 密钥；{@code apiKey} 仅写入，不回显且不参与 {@code toString}。</p>
 */
@Data
public class AiConfigUpdateRequest {

    /** AI 厂商（必填） */
    @NotNull(message = "请选择 AI 厂商")
    private AiProvider provider;

    /** 模型 ID（必填，最长 128 字符） */
    @NotBlank(message = "模型 ID 不能为空")
    @Size(max = 128, message = "模型 ID 不能超过 128 个字符")
    private String model;

    /** 新的 API 密钥（可选，最长 512 字符，仅写入不回显） */
    @Size(max = 512, message = "API 密钥长度不能超过 512 个字符")
    @ToString.Exclude
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String apiKey;
}
