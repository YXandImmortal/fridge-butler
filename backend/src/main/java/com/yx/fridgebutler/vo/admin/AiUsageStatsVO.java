package com.yx.fridgebutler.vo.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * AI 调用用量统计视图。
 * <p>包含累计请求数、当日请求数、成功/失败累计数及按日趋势列表。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiUsageStatsVO {
    /** 累计请求总数 */
    private long requestTotal;
    /** 当日请求数 */
    private long requestToday;
    /** 累计成功数 */
    private long successTotal;
    /** 累计失败数 */
    private long failureTotal;
    /** 按日请求趋势列表 */
    private List<AiRequestTrendVO> trend;
}
