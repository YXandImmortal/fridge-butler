package com.yx.fridgebutler.vo.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 管理端系统健康概览 VO。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemHealthOverviewVO {
    /** 整体状态：UP / DEGRADED / DOWN / UNKNOWN */
    private String overallStatus;
    /** 健康评分（0-100，无有效组件时为空） */
    private Double score;
    /** 检查时间 */
    private String checkedAt;
    /** 组件状态汇总 */
    private SystemHealthSummaryVO summary;
    /** 系统信息 */
    private SystemHealthSystemInfoVO systemInfo;
    /** 组件明细列表 */
    private List<SystemHealthComponentVO> components;
}
