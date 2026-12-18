package com.yx.fridgebutler.health;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 数据库连接健康检查。
 * <p>验证数据库连接可用性、测量连接耗时，并在使用 HikariCP 时附带连接池指标。</p>
 */
@Slf4j
@Component("databaseHealthIndicator")
public class DatabaseHealthIndicator implements HealthIndicator {

    private final DataSource dataSource;
    private final long warnLatencyMs;
    private final int validationTimeoutSeconds;

    public DatabaseHealthIndicator(DataSource dataSource,
                                   @Value("${health.database.warn-latency-ms:500}") long warnLatencyMs,
                                   @Value("${health.check-timeout-ms:2000}") long checkTimeoutMs) {
        this.dataSource = dataSource;
        this.warnLatencyMs = warnLatencyMs;
        this.validationTimeoutSeconds = Math.max(1, (int) Math.ceil(checkTimeoutMs / 1000.0));
    }

    @Override
    public Health health() {
        long startNanos = System.nanoTime();
        try (Connection connection = dataSource.getConnection()) {
            boolean valid = connection.isValid(validationTimeoutSeconds);
            long latencyMs = (System.nanoTime() - startNanos) / 1_000_000L;
            Map<String, Object> metrics = new LinkedHashMap<>();
            metrics.put("latencyMs", latencyMs);
            collectPoolMetrics(metrics);
            if (!valid) {
                return HealthCheckSupport.down(HealthCheckSupport.DOWN, "数据库连接不可用", metrics);
            }
            if (latencyMs > warnLatencyMs) {
                return HealthCheckSupport.up(HealthCheckSupport.WARN,
                        "数据库连接正常，但响应耗时偏高（" + latencyMs + "ms）", metrics);
            }
            return HealthCheckSupport.up(HealthCheckSupport.OK, "数据库连接正常", metrics);
        } catch (Exception e) {
            log.warn("数据库健康检查失败：{}", e.getClass().getSimpleName());
            return HealthCheckSupport.down(HealthCheckSupport.DOWN, "数据库连接失败", Map.of());
        }
    }

    private void collectPoolMetrics(Map<String, Object> metrics) {
        if (!(dataSource instanceof HikariDataSource hikariDataSource)) {
            return;
        }
        HikariPoolMXBean poolMxBean = hikariDataSource.getHikariPoolMXBean();
        if (poolMxBean == null) {
            return;
        }
        metrics.put("activeConnections", poolMxBean.getActiveConnections());
        metrics.put("idleConnections", poolMxBean.getIdleConnections());
        metrics.put("threadsAwaitingConnection", poolMxBean.getThreadsAwaitingConnection());
    }
}
