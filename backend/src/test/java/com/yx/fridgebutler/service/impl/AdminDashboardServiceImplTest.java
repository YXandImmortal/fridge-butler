package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.vo.admin.AdminDashboardStatsVO;
import com.yx.fridgebutler.vo.admin.AdminLogResponseTrendVO;
import com.yx.fridgebutler.vo.admin.AdminTrendVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminDashboardServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private BizFridgeRepository bizFridgeRepository;

    @Mock
    private BizFridgeItemRepository bizFridgeItemRepository;

    @Mock
    private SysOperLogRepository sysOperLogRepository;

    @InjectMocks
    private AdminDashboardServiceImpl dashboardService;

    @Test
    void shouldAggregateDashboardStatsAndTypeDistribution() {
        when(sysUserRepository.countByIsDeletedFalse()).thenReturn(10L);
        when(sysUserRepository.countByIsDeletedFalseAndCreateTimeGreaterThanEqual(any())).thenReturn(2L);
        when(sysUserRepository.countByIsDeletedFalseAndLastLoginTimeGreaterThanEqual(any())).thenReturn(5L);
        when(bizFridgeRepository.countByIsDeletedFalse()).thenReturn(3L);
        when(bizFridgeItemRepository.countByIsDeletedFalse()).thenReturn(4L);
        when(bizFridgeRepository.countFridgeGroupByType()).thenReturn(List.<Object[]>of(
                new Object[]{"家用冰箱", 3L},
                new Object[]{null, 1L}
        ));

        AdminDashboardStatsVO result = dashboardService.getStats();

        assertThat(result.getUserTotal()).isEqualTo(10L);
        assertThat(result.getUserToday()).isEqualTo(2L);
        assertThat(result.getFridgeTotal()).isEqualTo(3L);
        assertThat(result.getItemTotal()).isEqualTo(4L);
        assertThat(result.getActiveToday()).isEqualTo(5L);
        assertThat(result.getFridgeTypeDistribution())
                .extracting(distribution -> distribution.getName())
                .containsExactly("家用冰箱", "未分类");
        assertThat(result.getFridgeTypeDistribution())
                .extracting(distribution -> distribution.getValue())
                .containsExactly(3L, 1L);
    }

    @Test
    void shouldBuildContinuousTrendAndFillMissingDatesWithZero() {
        LocalDate today = LocalDate.now(ZONE);
        when(sysUserRepository.countNewUsersTrend(any())).thenReturn(List.<Object[]>of(
                new Object[]{today.toString(), 1L},
                new Object[]{today.minusDays(1).toString(), 2L}
        ));
        when(sysUserRepository.countActiveUsersTrend(any())).thenReturn(List.<Object[]>of(
                new Object[]{today.toString(), 1L}
        ));

        List<AdminTrendVO> result = dashboardService.getTrend(3);

        assertThat(result).hasSize(3);
        assertThat(result).extracting(AdminTrendVO::getDate)
                .containsExactly(today.minusDays(2).toString(),
                        today.minusDays(1).toString(), today.toString());
        assertThat(result).extracting(AdminTrendVO::getNewUsers)
                .containsExactly(0L, 2L, 1L);
        assertThat(result).extracting(AdminTrendVO::getActiveUsers)
                .containsExactly(0L, 0L, 1L);
    }

    @Test
    void shouldBuildContinuousLogResponseTrendAndFillMissingDays() {
        LocalDate today = LocalDate.now(ZONE);
        when(sysOperLogRepository.aggregateDailyDuration(any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{today.minusDays(1).toString(), 123.456, 500, 4L},
                new Object[]{today.toString(), 80.0, 120, 2L}
        ));

        List<AdminLogResponseTrendVO> result = dashboardService.getLogResponseTrend(3);

        assertThat(result).hasSize(3);
        assertThat(result).extracting(AdminLogResponseTrendVO::getDate)
                .containsExactly(today.minusDays(2).toString(),
                        today.minusDays(1).toString(), today.toString());
        assertThat(result).extracting(AdminLogResponseTrendVO::getAvgDurationMs)
                .containsExactly(null, 123.5, 80.0);
        assertThat(result).extracting(AdminLogResponseTrendVO::getMaxDurationMs)
                .containsExactly(null, 500, 120);
        assertThat(result).extracting(AdminLogResponseTrendVO::getLogCount)
                .containsExactly(0L, 4L, 2L);
    }

    @Test
    void shouldDefaultLogResponseTrendToFifteenDays() {
        LocalDate today = LocalDate.now(ZONE);
        when(sysOperLogRepository.aggregateDailyDuration(any(), any())).thenReturn(List.<Object[]>of());

        List<AdminLogResponseTrendVO> result = dashboardService.getLogResponseTrend(null);

        assertThat(result).hasSize(15);
        assertThat(result.get(0).getDate()).isEqualTo(today.minusDays(14).toString());
        assertThat(result.get(14).getDate()).isEqualTo(today.toString());
        assertThat(result).allSatisfy(item -> {
            assertThat(item.getAvgDurationMs()).isNull();
            assertThat(item.getMaxDurationMs()).isNull();
            assertThat(item.getLogCount()).isZero();
        });
    }

    @Test
    void shouldClampLogResponseTrendDaysToNinety() {
        when(sysOperLogRepository.aggregateDailyDuration(any(), any())).thenReturn(List.<Object[]>of());

        List<AdminLogResponseTrendVO> result = dashboardService.getLogResponseTrend(120);

        assertThat(result).hasSize(90);
    }
}
