package com.yx.fridgebutler.vo.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 系统健康单个组件状态 VO。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemHealthComponentVO {
    /** 组件标识 */
    private String key;
    /** 组件名称 */
    private String name;
    /** 组件状态：UP / DEGRADED / DOWN / UNKNOWN / DISABLED */
    private String status;
    /** 检查耗时（毫秒，部分组件可空） */
    private Long latencyMs;
    /** 状态提示信息 */
    private String message;
    /** 非敏感指标明细 */
    private Map<String, Object> details;
    /** 检查时间 */
    private String checkedAt;
}
