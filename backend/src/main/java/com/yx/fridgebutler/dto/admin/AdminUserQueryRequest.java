package com.yx.fridgebutler.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 管理员用户列表查询请求 DTO
 */
@Data
public class AdminUserQueryRequest {

    /**
     * 关键词（用户名或手机号模糊匹配）
     */
    private String keyword;

    /**
     * 账号状态：true=禁用，false=正常，null=全部
     */
    private Boolean status;

    /**
     * 排序字段：createTime 或 lastLoginTime，默认 createTime
     */
    private String sortField;

    /**
     * 排序方向：asc 或 desc，默认 desc
     */
    private String sortOrder;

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
