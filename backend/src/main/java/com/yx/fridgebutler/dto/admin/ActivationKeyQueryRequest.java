package com.yx.fridgebutler.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 激活密钥列表查询请求 DTO
 */
@Data
public class ActivationKeyQueryRequest {

    /**
     * 关键词（密钥码或备注模糊匹配）
     */
    private String keyword;

    /**
     * 状态筛选：UNUSED, ISSUED, BOUND, REVOKED, DESTROYED，null 表示全部
     */
    private String status;

    /**
     * 页码，从 1 开始，默认 1
     */
    @NotNull(message = "页码不能为空")
    @Min(value = 1, message = "页码不能小于1")
    private Integer page = 1;

    /**
     * 每页条数，默认 10，最大 100
     */
    @NotNull(message = "每页数量不能为空")
    @Min(value = 1, message = "每页数量不能小于1")
    @Max(value = 100, message = "每页数量不能超过100")
    private Integer size = 10;
}
