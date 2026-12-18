package com.yx.fridgebutler.health;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 数据库健康检查单元测试。
 */
@ExtendWith(MockitoExtension.class)
class DatabaseHealthIndicatorTest {

    @Mock
    private DataSource dataSource;

    @Mock
    private Connection connection;

    @Test
    void healthyConnectionReturnsOk() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(2)).thenReturn(true);
        DatabaseHealthIndicator indicator = new DatabaseHealthIndicator(dataSource, 500, 2000);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.OK);
        Map<String, Object> metrics = metrics(health);
        assertThat(metrics).containsKey("latencyMs");
        assertThat(metrics).doesNotContainKeys("activeConnections", "password", "jdbcUrl");
    }

    @Test
    void slowConnectionReturnsWarn() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(2)).thenAnswer(invocation -> {
            Thread.sleep(30L);
            return true;
        });
        DatabaseHealthIndicator indicator = new DatabaseHealthIndicator(dataSource, 5, 2000);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.WARN);
        assertThat(health.getDetails().get(HealthCheckSupport.MESSAGE).toString())
                .contains("响应耗时偏高");
    }

    @Test
    void invalidConnectionReturnsDown() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(2)).thenReturn(false);
        DatabaseHealthIndicator indicator = new DatabaseHealthIndicator(dataSource, 500, 2000);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DOWN);
    }

    @Test
    void connectionFailureReturnsDownWithoutLeakingSensitiveMessage() throws Exception {
        when(dataSource.getConnection())
                .thenThrow(new SQLException("jdbc:mysql://db-host/fridge password=secret"));
        DatabaseHealthIndicator indicator = new DatabaseHealthIndicator(dataSource, 500, 2000);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry(HealthCheckSupport.LEVEL, HealthCheckSupport.DOWN);
        assertThat(health.getDetails().get(HealthCheckSupport.MESSAGE)).isEqualTo("数据库连接失败");
        String serialized = health.getDetails().toString();
        assertThat(serialized).doesNotContain("secret").doesNotContain("jdbc").doesNotContain("db-host");
    }

    @Test
    void hikariDataSourceIncludesPoolMetrics() throws Exception {
        HikariDataSource hikariDataSource = mock(HikariDataSource.class);
        HikariPoolMXBean poolMXBean = mock(HikariPoolMXBean.class);
        when(hikariDataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(2)).thenReturn(true);
        when(hikariDataSource.getHikariPoolMXBean()).thenReturn(poolMXBean);
        when(poolMXBean.getActiveConnections()).thenReturn(2);
        when(poolMXBean.getIdleConnections()).thenReturn(3);
        when(poolMXBean.getThreadsAwaitingConnection()).thenReturn(1);
        DatabaseHealthIndicator indicator = new DatabaseHealthIndicator(hikariDataSource, 500, 2000);

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        Map<String, Object> metrics = metrics(health);
        assertThat(metrics).containsEntry("activeConnections", 2)
                .containsEntry("idleConnections", 3)
                .containsEntry("threadsAwaitingConnection", 1);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> metrics(Health health) {
        return (Map<String, Object>) health.getDetails().get(HealthCheckSupport.METRICS);
    }
}
