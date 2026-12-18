package com.yx.fridgebutler.health;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 磁盘空间使用率健康检查。
 */
@Slf4j
@Component("diskHealthIndicator")
public class DiskHealthIndicator implements HealthIndicator {

    private final String path;
    private final double warnPercent;
    private final double criticalPercent;

    public DiskHealthIndicator(@Value("${health.disk.path:.}") String path,
                               @Value("${health.disk.warn-percent:80}") double warnPercent,
                               @Value("${health.disk.critical-percent:90}") double criticalPercent) {
        this.path = path;
        this.warnPercent = warnPercent;
        this.criticalPercent = criticalPercent;
    }

    @Override
    public Health health() {
        try {
            File directory = new File(path);
            if (!directory.exists() || !directory.isDirectory()) {
                log.warn("磁盘健康检查路径不可用：{}", path);
                return HealthCheckSupport.down(HealthCheckSupport.DOWN, "磁盘路径不可用", Map.of());
            }
            long total = directory.getTotalSpace();
            long usable = directory.getUsableSpace();
            if (total <= 0L) {
                Map<String, Object> metrics = new LinkedHashMap<>();
                metrics.put("totalBytes", 0L);
                metrics.put("freeBytes", Math.max(0L, usable));
                return HealthCheckSupport.up(HealthCheckSupport.UNKNOWN, "无法获取磁盘空间信息", metrics);
            }
            long used = total - usable;
            double usagePercent = HealthCheckSupport.round1(used * 100.0 / total);
            Map<String, Object> metrics = new LinkedHashMap<>();
            metrics.put("usagePercent", usagePercent);
            metrics.put("totalBytes", total);
            metrics.put("freeBytes", usable);
            if (usagePercent >= criticalPercent) {
                return HealthCheckSupport.down(HealthCheckSupport.DOWN,
                        "磁盘空间使用率过高（" + usagePercent + "%）", metrics);
            }
            if (usagePercent >= warnPercent) {
                return HealthCheckSupport.up(HealthCheckSupport.WARN,
                        "磁盘空间使用率偏高（" + usagePercent + "%）", metrics);
            }
            return HealthCheckSupport.up(HealthCheckSupport.OK, "磁盘空间正常", metrics);
        } catch (Exception e) {
            log.warn("磁盘健康检查失败：{}", e.getClass().getSimpleName());
            return HealthCheckSupport.down(HealthCheckSupport.DOWN, "磁盘健康检查异常", Map.of());
        }
    }
}
