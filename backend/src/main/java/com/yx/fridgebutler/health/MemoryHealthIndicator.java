package com.yx.fridgebutler.health;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JVM 堆内存健康检查。
 */
@Slf4j
@Component("memoryHealthIndicator")
public class MemoryHealthIndicator implements HealthIndicator {

    private static final double BYTES_PER_MB = 1024.0 * 1024.0;

    private final double warnPercent;
    private final double criticalPercent;

    public MemoryHealthIndicator(@Value("${health.memory.warn-percent:85}") double warnPercent,
                                 @Value("${health.memory.critical-percent:95}") double criticalPercent) {
        this.warnPercent = warnPercent;
        this.criticalPercent = criticalPercent;
    }

    @Override
    public Health health() {
        try {
            MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
            int threadCount = ManagementFactory.getThreadMXBean().getThreadCount();
            return evaluate(heap.getUsed(), heap.getMax(), threadCount);
        } catch (Exception e) {
            log.warn("内存健康检查失败：{}", e.getClass().getSimpleName());
            return HealthCheckSupport.down(HealthCheckSupport.DOWN, "内存健康检查异常", Map.of());
        }
    }

    /**
     * 根据堆内存使用情况计算健康结果（包级可见，便于单元测试）。
     */
    Health evaluate(long heapUsed, long heapMax, int threadCount) {
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("heapUsedMb", HealthCheckSupport.round1(heapUsed / BYTES_PER_MB));
        metrics.put("threadCount", threadCount);
        if (heapMax <= 0L) {
            metrics.put("heapMaxMb", 0.0);
            metrics.put("usagePercent", 0.0);
            return HealthCheckSupport.up(HealthCheckSupport.UNKNOWN, "无法获取堆内存上限", metrics);
        }
        double usagePercent = HealthCheckSupport.round1(heapUsed * 100.0 / heapMax);
        metrics.put("heapMaxMb", HealthCheckSupport.round1(heapMax / BYTES_PER_MB));
        metrics.put("usagePercent", usagePercent);
        if (usagePercent >= criticalPercent) {
            return HealthCheckSupport.down(HealthCheckSupport.DOWN,
                    "JVM 堆内存使用率过高（" + usagePercent + "%）", metrics);
        }
        if (usagePercent >= warnPercent) {
            return HealthCheckSupport.up(HealthCheckSupport.WARN,
                    "JVM 堆内存使用率偏高（" + usagePercent + "%）", metrics);
        }
        return HealthCheckSupport.up(HealthCheckSupport.OK, "JVM 内存使用正常", metrics);
    }
}
