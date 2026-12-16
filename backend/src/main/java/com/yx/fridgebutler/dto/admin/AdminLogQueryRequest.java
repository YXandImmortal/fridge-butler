package com.yx.fridgebutler.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 管理员操作日志查询请求 DTO
 */
@Data
public class AdminLogQueryRequest {

    /**
     * 关键词（模糊匹配操作用户名或请求URI）
     */
    private String keyword;

    /**
     * 请求方法：GET/POST/PUT/DELETE/PATCH
     */
    private String method;

    /**
     * 响应状态码范围：200(2xx)/400(4xx)/500(5xx)
     */
    private Integer statusCode;

    /**
     * 开始日期（yyyy-MM-dd），包含当天
     */
    private String startDate;

    /**
     * 结束日期（yyyy-MM-dd），包含当天
     */
    private String endDate;

    /**
     * 页码，从 1 开始，默认 1
     */
    @NotNull(message = "页码不能为空")
    @Min(value = 1, message = "页码不能小于1")
    private Integer page = 1;

    /**
     * 每页条数，默认 20，最大 100
     */
    @NotNull(message = "每页数量不能为空")
    @Min(value = 1, message = "每页数量不能小于1")
    @Max(value = 100, message = "每页数量不能超过100")
    private Integer size = 20;
}
