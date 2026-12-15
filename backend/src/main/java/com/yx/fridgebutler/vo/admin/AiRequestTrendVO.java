package com.yx.fridgebutler.vo.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 请求趋势日统计数据。
 * <p>表示上海时区某个自然日内的请求总数、成功数与失败数。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiRequestTrendVO {
    /** 日期（yyyy-MM-dd，上海时区） */
    private String date;
    /** 当日请求总数 */
    private long totalCount;
    /** 当日成功数 */
    private long successCount;
    /** 当日失败数 */
    private long failureCount;
}
