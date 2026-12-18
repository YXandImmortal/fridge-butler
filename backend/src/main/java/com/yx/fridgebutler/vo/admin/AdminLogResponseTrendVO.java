package com.yx.fridgebutler.vo.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理员日志响应时间按天趋势 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminLogResponseTrendVO {

    /**
     * 日期（yyyy-MM-dd）
     */
    private String date;

    /**
     * 当日平均响应耗时（毫秒），无日志时为 null
     */
    private Double avgDurationMs;

    /**
     * 当日最大响应耗时（毫秒），无日志时为 null
     */
    private Integer maxDurationMs;

    /**
     * 当日日志条数，无日志时为 0
     */
    private Long logCount;
}