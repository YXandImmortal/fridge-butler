package com.yx.fridgebutler.vo.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 系统健康组件状态统计 VO。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemHealthSummaryVO {
    /** 正常组件数 */
    private long up;
    /** 关注/降级组件数 */
    private long degraded;
    /** 异常组件数 */
    private long down;
    /** 未知组件数 */
    private long unknown;
    /** 已禁用/未配置组件数 */
    private long disabled;
}
