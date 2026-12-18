package com.yx.fridgebutler.health;

import com.yx.fridgebutler.vo.admin.SystemHealthComponentVO;
import com.yx.fridgebutler.vo.admin.SystemHealthOverviewVO;
import com.yx.fridgebutler.vo.admin.SystemHealthSummaryVO;
import com.yx.fridgebutler.vo.admin.SystemHealthSystemInfoVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.lang.management.ManagementFactory;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端系统健康概览聚合服务。
 * <p>调用各 HealthIndicator，转换为带统一状态、评分、组件明细与系统信息的概览对象，并按配置缓存结果。</p>
 */
@Slf4j
@Service
public class HealthOverviewService {

    /** 检查时间展示时区 */
    private static final ZoneId ZONE_SHANGHAI = ZoneId.of("Asia/Shanghai");
    /** 检查时间格式 */
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 提示信息最大长度 */
    private static final int MAX_MESSAGE_LENGTH = 200;

    /** 组件规格（固定顺序、名称、权重与检查器） */
    private final List<ComponentSpec> componentSpecs;
    /** 环境信息，用于读取运行 profile */
    private final Environment environment;
    /** 缓存有效时长（毫秒，0 表示不缓存） */
    private final long cacheTtlMillis;
    /** 系统名称 */
    private final String systemName;
    /** 系统版本 */
    private final String systemVersion;
    /** 构建时间标识 */
    private final String buildTime;
    /** 刷新互斥锁，避免并发重复检查 */
    private final Object refreshLock = new Object();
    /** 最近一次成功生成的健康概览 */
    private volatile SystemHealthOverviewVO cachedOverview;
    /** 最近一次成功生成健康概览的时间戳 */
    private volatile long cachedAtMillis;

    public HealthOverviewService(DatabaseHealthIndicator databaseHealthIndicator,
                                 DiskHealthIndicator diskHealthIndicator,
                                 MemoryHealthIndicator memoryHealthIndicator,
                                 ApiHealthIndicator apiHealthIndicator,
                                 AiHealthIndicator aiHealthIndicator,
                                 MailHealthIndicator mailHealthIndicator,
                                 Environment environment,
                                 @Value("${health.cache-ttl-seconds:30}") long cacheTtlSeconds,
                                 @Value("${system.name:}") String systemName,
                                 @Value("${system.version:}") String systemVersion,
                                 @Value("${system.build-time:}") String buildTime) {
        this.componentSpecs = List.of(
                new ComponentSpec("database", "数据库", 30, databaseHealthIndicator),
                new ComponentSpec("disk", "磁盘空间", 15, diskHealthIndicator),
                new ComponentSpec("memory", "JVM 内存", 15, memoryHealthIndicator),
                new ComponentSpec("api", "API 请求", 25, apiHealthIndicator),
                new ComponentSpec("ai", "AI 服务", 10, aiHealthIndicator),
                new ComponentSpec("mail", "邮件服务", 5, mailHealthIndicator)
        );
        this.environment = environment;
        this.cacheTtlMillis = Math.max(0L, cacheTtlSeconds) * 1000L;
        this.systemName = systemName;
        this.systemVersion = systemVersion;
        this.buildTime = buildTime;
    }

    /**
     * 获取系统健康概览。
     * <p>在缓存有效期内直接返回最近一次结果；并发刷新时只执行一次检查；检查异常时回退到最近缓存或基础降级结果。</p>
     *
     * @return 系统健康概览
     */
    public SystemHealthOverviewVO getOverview() {
        SystemHealthOverviewVO snapshot = cachedOverview;
        if (snapshot != null && cacheTtlMillis > 0L
                && System.currentTimeMillis() - cachedAtMillis < cacheTtlMillis) {
            return snapshot;
        }
        synchronized (refreshLock) {
            snapshot = cachedOverview;
            long now = System.currentTimeMillis();
            if (snapshot != null && cacheTtlMillis > 0L && now - cachedAtMillis < cacheTtlMillis) {
                return snapshot;
            }
            try {
                SystemHealthOverviewVO overview = buildOverview();
                cachedOverview = overview;
                cachedAtMillis = System.currentTimeMillis();
                return overview;
            } catch (Exception e) {
                log.error("构建系统健康概览失败：{}", e.getClass().getSimpleName());
                if (snapshot != null) {
                    return snapshot;
                }
                return buildFallbackOverview();
            }
        }
    }

    /**
     * 执行全部组件检查并组装概览。
     */
    private SystemHealthOverviewVO buildOverview() {
        String checkedAt = ZonedDateTime.now(ZONE_SHANGHAI).format(TIME_FORMATTER);
        List<SystemHealthComponentVO> components = new ArrayList<>(componentSpecs.size());
        long up = 0L;
        long degraded = 0L;
        long down = 0L;
        long unknown = 0L;
        long disabled = 0L;
        double weightedScore = 0.0;
        long totalWeight = 0L;
        boolean hasDown = false;
        boolean hasDegraded = false;

        for (ComponentSpec spec : componentSpecs) {
            SystemHealthComponentVO component = checkComponent(spec, checkedAt);
            components.add(component);
            switch (component.getStatus()) {
                case "UP" -> {
                    up++;
                    weightedScore += spec.weight() * 100.0;
                    totalWeight += spec.weight();
                }
                case "DEGRADED" -> {
                    degraded++;
                    weightedScore += spec.weight() * 60.0;
                    totalWeight += spec.weight();
                    hasDegraded = true;
                }
                case "DOWN" -> {
                    down++;
                    totalWeight += spec.weight();
                    hasDown = true;
                }
                case "DISABLED" -> disabled++;
                default -> unknown++;
            }
        }

        Double score = totalWeight > 0L ? HealthCheckSupport.round1(weightedScore / totalWeight) : null;
        String overallStatus;
        if (hasDown) {
            overallStatus = "DOWN";
        } else if (hasDegraded) {
            overallStatus = "DEGRADED";
        } else if (totalWeight == 0L) {
            overallStatus = "UNKNOWN";
        } else {
            overallStatus = "UP";
        }

        return SystemHealthOverviewVO.builder()
                .overallStatus(overallStatus)
                .score(score)
                .checkedAt(checkedAt)
                .summary(SystemHealthSummaryVO.builder()
                        .up(up)
                        .degraded(degraded)
                        .down(down)
                        .unknown(unknown)
                        .disabled(disabled)
                        .build())
                .systemInfo(buildSystemInfo())
                .components(components)
                .build();
    }

    /**
     * 检查单个组件；异常时降级为 DOWN 组件，避免影响其他组件。
     */
    private SystemHealthComponentVO checkComponent(ComponentSpec spec, String checkedAt) {
        try {
            Health health = spec.indicator().health();
            return toComponent(spec, health, checkedAt);
        } catch (Exception e) {
            log.warn("系统健康组件检查异常：{}（{}）", spec.key(), e.getClass().getSimpleName());
            return SystemHealthComponentVO.builder()
                    .key(spec.key())
                    .name(spec.name())
                    .status("DOWN")
                    .message("健康检查执行异常")
                    .details(Collections.emptyMap())
                    .checkedAt(checkedAt)
                    .build();
        }
    }

    /**
     * 将 Spring Health 转换为管理端组件视图。
     */
    private SystemHealthComponentVO toComponent(ComponentSpec spec, Health health, String checkedAt) {
        if (health == null) {
            return SystemHealthComponentVO.builder()
                    .key(spec.key())
                    .name(spec.name())
                    .status("UNKNOWN")
                    .message("健康检查未返回结果")
                    .details(Collections.emptyMap())
                    .checkedAt(checkedAt)
                    .build();
        }
        Map<String, Object> healthDetails = health.getDetails() != null
                ? health.getDetails() : Collections.emptyMap();
        Map<String, Object> rawMetrics = extractMetrics(healthDetails);
        Map<String, Object> metrics = sanitizeMetrics(rawMetrics);
        String level = asString(healthDetails.get(HealthCheckSupport.LEVEL));
        String status = resolveStatus(level, health.getStatus());
        String message = truncate(asString(healthDetails.get(HealthCheckSupport.MESSAGE)), status);
        Long latencyMs = extractLatency(rawMetrics);

        return SystemHealthComponentVO.builder()
                .key(spec.key())
                .name(spec.name())
                .status(status)
                .latencyMs(latencyMs)
                .message(message)
                .details(metrics)
                .checkedAt(checkedAt)
                .build();
    }

    /**
     * 根据业务级别与 Spring Health 状态映射组件状态。
     */
    private String resolveStatus(String level, Status healthStatus) {
        String code = healthStatus != null ? healthStatus.getCode() : "";
        if (Status.DOWN.getCode().equals(code) || HealthCheckSupport.DOWN.equals(level)) {
            return "DOWN";
        }
        if (HealthCheckSupport.DISABLED.equals(level)) {
            return "DISABLED";
        }
        if (Status.UNKNOWN.getCode().equals(code) || HealthCheckSupport.UNKNOWN.equals(level)) {
            return "UNKNOWN";
        }
        if (HealthCheckSupport.WARN.equals(level) || Status.OUT_OF_SERVICE.getCode().equals(code)) {
            return "DEGRADED";
        }
        if (Status.UP.getCode().equals(code)) {
            return "UP";
        }
        return "UNKNOWN";
    }

    /**
     * 从 Health details 中取出 metrics 映射。
     */
    private Map<String, Object> extractMetrics(Map<String, Object> healthDetails) {
        Object metrics = healthDetails.get(HealthCheckSupport.METRICS);
        if (!(metrics instanceof Map<?, ?> map)) {
            return Collections.emptyMap();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        return result;
    }

    /**
     * 仅保留非敏感基础类型指标，过滤复杂对象与空值。
     */
    private Map<String, Object> sanitizeMetrics(Map<String, Object> rawMetrics) {
        Map<String, Object> sanitized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : rawMetrics.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Number || value instanceof Boolean || value instanceof String) {
                sanitized.put(entry.getKey(), value);
            }
        }
        return sanitized;
    }

    /**
     * 读取数据库延迟指标（毫秒）。
     */
    private Long extractLatency(Map<String, Object> metrics) {
        Object latency = metrics.get("latencyMs");
        return latency instanceof Number number ? number.longValue() : null;
    }

    /**
     * 组装系统信息。
     */
    private SystemHealthSystemInfoVO buildSystemInfo() {
        String[] activeProfiles = environment.getActiveProfiles();
        String profile = activeProfiles.length == 0 ? "default" : String.join(",", activeProfiles);
        long uptimeSeconds = ManagementFactory.getRuntimeMXBean().getUptime() / 1000L;
        return SystemHealthSystemInfoVO.builder()
                .systemName(defaultText(systemName, "--"))
                .version(defaultText(systemVersion, "--"))
                .profile(profile)
                .buildTime(defaultText(buildTime, "--"))
                .uptimeSeconds(uptimeSeconds)
                .build();
    }

    /**
     * 极端异常且无缓存时返回的基础降级概览。
     */
    private SystemHealthOverviewVO buildFallbackOverview() {
        String checkedAt = ZonedDateTime.now(ZONE_SHANGHAI).format(TIME_FORMATTER);
        SystemHealthSystemInfoVO systemInfo;
        try {
            systemInfo = buildSystemInfo();
        } catch (Exception e) {
            systemInfo = SystemHealthSystemInfoVO.builder()
                    .systemName(defaultText(systemName, "--"))
                    .version(defaultText(systemVersion, "--"))
                    .profile("default")
                    .buildTime(defaultText(buildTime, "--"))
                    .uptimeSeconds(0L)
                    .build();
        }
        return SystemHealthOverviewVO.builder()
                .overallStatus("UNKNOWN")
                .score(null)
                .checkedAt(checkedAt)
                .summary(SystemHealthSummaryVO.builder().build())
                .systemInfo(systemInfo)
                .components(Collections.emptyList())
                .build();
    }

    private String asString(Object value) {
        return value instanceof String text ? text : "";
    }

    private String defaultText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private String truncate(String message, String status) {
        String text = message == null ? "" : message.trim();
        if (text.isEmpty()) {
            text = switch (status) {
                case "UP" -> "运行正常";
                case "DEGRADED" -> "需要关注";
                case "DOWN" -> "运行异常";
                case "DISABLED" -> "未启用";
                default -> "状态未知";
            };
        }
        if (text.length() > MAX_MESSAGE_LENGTH) {
            return text.substring(0, MAX_MESSAGE_LENGTH) + "...";
        }
        return text;
    }

    /**
     * 组件规格定义。
     */
    private record ComponentSpec(String key, String name, int weight, HealthIndicator indicator) {
    }
}
