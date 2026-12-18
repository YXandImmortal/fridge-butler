package com.yx.fridgebutler.vo.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 系统健康概览中的系统信息 VO。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemHealthSystemInfoVO {
    /** 系统名称 */
    private String systemName;
    /** 系统版本 */
    private String version;
    /** 运行环境 profile */
    private String profile;
    /** 构建时间标识 */
    private String buildTime;
    /** 已运行秒数 */
    private long uptimeSeconds;
}
