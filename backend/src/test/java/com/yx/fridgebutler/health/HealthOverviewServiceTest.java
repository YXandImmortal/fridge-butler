package com.yx.fridgebutler.health;

import com.yx.fridgebutler.vo.admin.SystemHealthComponentVO;
import com.yx.fridgebutler.vo.admin.SystemHealthOverviewVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Health;
import org.springframework.core.env.Environment;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 系统健康概览聚合服务单元测试。
 */
@ExtendWith(MockitoExtension.class)
class HealthOverviewServiceTest {

    @Mock
    private DatabaseHealthIndicator databaseHealthIndicator;

    @Mock
    private DiskHealthIndicator diskHealthIndicator;

    @Mock
    private MemoryHealthIndicator memoryHealthIndicator;

    @Mock
    private ApiHealthIndicator apiHealthIndicator;

    @Mock
    private AiHealthIndicator aiHealthIndicator;

    @Mock
    private MailHealthIndicator mailHealthIndicator;

    @Mock
    private Environment environment;

    @Test
    void aggregatesHealthyComponentsAndSanitizesMetrics() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        stubIndicators(
                HealthCheckSupport.up(HealthCheckSupport.OK, "数据库连接正常",
                        Map.of("latencyMs", 42L, "activeConnections", 3, "rawObject", new Object())),
                ok("磁盘空间正常"),
                ok("JVM 内存使用正常"),
                ok("近期 API 请求状态正常"),
                HealthCheckSupport.up(HealthCheckSupport.DISABLED, "AI 助手功能已关闭", Map.of("configured", false)),
                HealthCheckSupport.up(HealthCheckSupport.DISABLED, "邮件服务未配置", Map.of("configured", false))
        );
        HealthOverviewService service = createService(60);

        SystemHealthOverviewVO overview = service.getOverview();

        assertThat(overview.getOverallStatus()).isEqualTo("UP");
        assertThat(overview.getScore()).isEqualTo(100.0);
        assertThat(overview.getSummary().getUp()).isEqualTo(4);
        assertThat(overview.getSummary().getDisabled()).isEqualTo(2);
        assertThat(overview.getSummary().getDown()).isZero();
        assertThat(overview.getComponents()).extracting(SystemHealthComponentVO::getKey)
                .containsExactly("database", "disk", "memory", "api", "ai", "mail");
        SystemHealthComponentVO database = overview.getComponents().getFirst();
        assertThat(database.getLatencyMs()).isEqualTo(42L);
        assertThat(database.getDetails()).containsEntry("latencyMs", 42L)
                .containsEntry("activeConnections", 3)
                .doesNotContainKey("rawObject");
        assertThat(overview.getComponents().get(4).getStatus()).isEqualTo("DISABLED");
        assertThat(overview.getCheckedAt()).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
        assertThat(overview.getSystemInfo().getSystemName()).isEqualTo("智鲜·引擎");
        assertThat(overview.getSystemInfo().getVersion()).isEqualTo("release 1.0.0");
        assertThat(overview.getSystemInfo().getProfile()).isEqualTo("dev");
        assertThat(overview.getSystemInfo().getBuildTime()).isEqualTo("20261218-01");
        assertThat(overview.getSystemInfo().getUptimeSeconds()).isGreaterThanOrEqualTo(0L);
    }

    @Test
    void degradedComponentLowersScoreAndOverallStatus() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        stubIndicators(
                ok("数据库连接正常"),
                HealthCheckSupport.up(HealthCheckSupport.WARN, "磁盘空间使用率偏高（82.0%）", Map.of()),
                ok("JVM 内存使用正常"),
                ok("近期 API 请求状态正常"),
                ok("AI 服务近期调用正常"),
                ok("邮件服务已配置")
        );
        HealthOverviewService service = createService(60);

        SystemHealthOverviewVO overview = service.getOverview();

        assertThat(overview.getOverallStatus()).isEqualTo("DEGRADED");
        assertThat(overview.getScore()).isEqualTo(94.0);
        assertThat(overview.getSummary().getDegraded()).isEqualTo(1);
        assertThat(overview.getSummary().getUp()).isEqualTo(5);
        assertThat(overview.getComponents().get(1).getStatus()).isEqualTo("DEGRADED");
    }

    @Test
    void downComponentHasPriorityAndZeroWeightContribution() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        stubIndicators(
                HealthCheckSupport.down(HealthCheckSupport.DOWN, "数据库连接失败", Map.of()),
                HealthCheckSupport.up(HealthCheckSupport.WARN, "磁盘空间使用率偏高", Map.of()),
                ok("JVM 内存使用正常"),
                ok("近期 API 请求状态正常"),
                ok("AI 服务近期调用正常"),
                ok("邮件服务已配置")
        );
        HealthOverviewService service = createService(60);

        SystemHealthOverviewVO overview = service.getOverview();

        assertThat(overview.getOverallStatus()).isEqualTo("DOWN");
        assertThat(overview.getScore()).isEqualTo(64.0);
        assertThat(overview.getSummary().getDown()).isEqualTo(1);
        assertThat(overview.getSummary().getDegraded()).isEqualTo(1);
        assertThat(overview.getComponents().getFirst().getStatus()).isEqualTo("DOWN");
    }

    @Test
    void unknownAndDisabledComponentsAreExcludedFromScoreDenominator() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        stubIndicators(
                ok("数据库连接正常"),
                ok("磁盘空间正常"),
                ok("JVM 内存使用正常"),
                HealthCheckSupport.up(HealthCheckSupport.UNKNOWN, "近期请求样本不足", Map.of()),
                HealthCheckSupport.up(HealthCheckSupport.DISABLED, "AI 助手功能已关闭", Map.of()),
                HealthCheckSupport.up(HealthCheckSupport.DISABLED, "邮件服务未配置", Map.of())
        );
        HealthOverviewService service = createService(60);

        SystemHealthOverviewVO overview = service.getOverview();

        assertThat(overview.getOverallStatus()).isEqualTo("UP");
        assertThat(overview.getScore()).isEqualTo(100.0);
        assertThat(overview.getSummary().getUp()).isEqualTo(3);
        assertThat(overview.getSummary().getUnknown()).isEqualTo(1);
        assertThat(overview.getSummary().getDisabled()).isEqualTo(2);
    }

    @Test
    void allComponentsExcludedYieldsUnknownAndNullScore() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        Health unknown = HealthCheckSupport.up(HealthCheckSupport.UNKNOWN, "状态未知", Map.of());
        stubIndicators(unknown, unknown, unknown, unknown, unknown, unknown);
        HealthOverviewService service = createService(60);

        SystemHealthOverviewVO overview = service.getOverview();

        assertThat(overview.getOverallStatus()).isEqualTo("UNKNOWN");
        assertThat(overview.getScore()).isNull();
        assertThat(overview.getSummary().getUnknown()).isEqualTo(6);
    }

    @Test
    void indicatorExceptionBecomesDownComponentWithoutAffectingOthers() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        when(databaseHealthIndicator.health()).thenThrow(new IllegalStateException("boom"));
        when(diskHealthIndicator.health()).thenReturn(ok("磁盘空间正常"));
        when(memoryHealthIndicator.health()).thenReturn(ok("JVM 内存使用正常"));
        when(apiHealthIndicator.health()).thenReturn(ok("近期 API 请求状态正常"));
        when(aiHealthIndicator.health()).thenReturn(ok("AI 服务近期调用正常"));
        when(mailHealthIndicator.health()).thenReturn(ok("邮件服务已配置"));
        HealthOverviewService service = createService(60);

        SystemHealthOverviewVO overview = service.getOverview();

        assertThat(overview.getOverallStatus()).isEqualTo("DOWN");
        assertThat(overview.getComponents()).hasSize(6);
        SystemHealthComponentVO database = overview.getComponents().getFirst();
        assertThat(database.getStatus()).isEqualTo("DOWN");
        assertThat(database.getMessage()).isEqualTo("健康检查执行异常");
    }

    @Test
    void nullHealthBecomesUnknownComponent() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        stubIndicators(
                null,
                ok("磁盘空间正常"),
                ok("JVM 内存使用正常"),
                ok("近期 API 请求状态正常"),
                ok("AI 服务近期调用正常"),
                ok("邮件服务已配置")
        );
        HealthOverviewService service = createService(60);

        SystemHealthOverviewVO overview = service.getOverview();

        assertThat(overview.getComponents().getFirst().getStatus()).isEqualTo("UNKNOWN");
        assertThat(overview.getOverallStatus()).isEqualTo("UP");
    }

    @Test
    void cachesOverviewWithinTtl() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        stubIndicators(ok("数据库"), ok("磁盘"), ok("内存"), ok("API"), ok("AI"), ok("邮件"));
        HealthOverviewService service = createService(60);

        SystemHealthOverviewVO first = service.getOverview();
        SystemHealthOverviewVO second = service.getOverview();

        assertThat(second).isSameAs(first);
        verify(databaseHealthIndicator, times(1)).health();
        verify(diskHealthIndicator, times(1)).health();
        verify(aiHealthIndicator, times(1)).health();
    }

    @Test
    void refreshesEveryCallWhenTtlIsZero() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        stubIndicators(ok("数据库"), ok("磁盘"), ok("内存"), ok("API"), ok("AI"), ok("邮件"));
        HealthOverviewService service = createService(0);

        service.getOverview();
        service.getOverview();

        verify(databaseHealthIndicator, times(2)).health();
    }

    @Test
    void concurrentRequestsShareSingleRefresh() throws Exception {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        when(databaseHealthIndicator.health()).thenAnswer(invocation -> {
            Thread.sleep(100L);
            return ok("数据库");
        });
        when(diskHealthIndicator.health()).thenReturn(ok("磁盘"));
        when(memoryHealthIndicator.health()).thenReturn(ok("内存"));
        when(apiHealthIndicator.health()).thenReturn(ok("API"));
        when(aiHealthIndicator.health()).thenReturn(ok("AI"));
        when(mailHealthIndicator.health()).thenReturn(ok("邮件"));
        HealthOverviewService service = createService(60);
        ExecutorService executor = Executors.newFixedThreadPool(4);
        CountDownLatch startGate = new CountDownLatch(1);
        try {
            List<Future<SystemHealthOverviewVO>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < 4; i++) {
                futures.add(executor.submit(() -> {
                    startGate.await();
                    return service.getOverview();
                }));
            }
            startGate.countDown();
            for (Future<SystemHealthOverviewVO> future : futures) {
                assertThat(future.get(5, TimeUnit.SECONDS).getOverallStatus()).isEqualTo("UP");
            }
        } finally {
            executor.shutdownNow();
        }

        verify(databaseHealthIndicator, times(1)).health();
    }

    private HealthOverviewService createService(long cacheTtlSeconds) {
        return new HealthOverviewService(
                databaseHealthIndicator,
                diskHealthIndicator,
                memoryHealthIndicator,
                apiHealthIndicator,
                aiHealthIndicator,
                mailHealthIndicator,
                environment,
                cacheTtlSeconds,
                "智鲜·引擎",
                "release 1.0.0",
                "20261218-01"
        );
    }

    private void stubIndicators(Health database, Health disk, Health memory, Health api, Health ai, Health mail) {
        when(databaseHealthIndicator.health()).thenReturn(database);
        when(diskHealthIndicator.health()).thenReturn(disk);
        when(memoryHealthIndicator.health()).thenReturn(memory);
        when(apiHealthIndicator.health()).thenReturn(api);
        when(aiHealthIndicator.health()).thenReturn(ai);
        when(mailHealthIndicator.health()).thenReturn(mail);
    }

    private Health ok(String message) {
        return HealthCheckSupport.up(HealthCheckSupport.OK, message, Map.of());
    }
}
