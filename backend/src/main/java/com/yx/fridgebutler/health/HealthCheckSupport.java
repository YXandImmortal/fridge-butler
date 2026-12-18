package com.yx.fridgebutler.health;

import org.springframework.boot.health.contributor.Health;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 系统健康检查公共辅助方法。
 * <p>统一各 HealthIndicator 的 details 结构，便于管理端聚合服务解析。</p>
 */
public final class HealthCheckSupport {

    /** details 中业务级别键 */
    public static final String LEVEL = "level";
    /** details 中提示信息键 */
    public static final String MESSAGE = "message";
    /** details 中指标集合键 */
    public static final String METRICS = "metrics";

    public static final String OK = "OK";
    public static final String WARN = "WARN";
    public static final String DOWN = "DOWN";
    public static final String UNKNOWN = "UNKNOWN";
    public static final String DISABLED = "DISABLED";

    private HealthCheckSupport() {
    }

    /**
     * 构造 UP 状态的 Health（包含 WARN / UNKNOWN / DISABLED 业务级别）。
     */
    public static Health up(String level, String message, Map<String, Object> metrics) {
        return Health.up()
                .withDetail(LEVEL, level == null ? OK : level)
                .withDetail(MESSAGE, message == null ? "" : message)
                .withDetail(METRICS, copyMetrics(metrics))
                .build();
    }

    /**
     * 构造 DOWN 状态的 Health。
     */
    public static Health down(String level, String message, Map<String, Object> metrics) {
        return Health.down()
                .withDetail(LEVEL, level == null ? DOWN : level)
                .withDetail(MESSAGE, message == null ? "" : message)
                .withDetail(METRICS, copyMetrics(metrics))
                .build();
    }

    private static Map<String, Object> copyMetrics(Map<String, Object> metrics) {
        if (metrics == null || metrics.isEmpty()) {
            return Collections.emptyMap();
        }
        return new LinkedHashMap<>(metrics);
    }

    /**
     * 四舍五入保留 1 位小数。
     */
    public static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
