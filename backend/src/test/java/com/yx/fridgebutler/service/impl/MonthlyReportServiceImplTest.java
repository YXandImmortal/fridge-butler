package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.BizDailyFreshnessSnapshot;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizMonthlyReport;
import com.yx.fridgebutler.entity.BizUserBadge;
import com.yx.fridgebutler.entity.BizUserExp;
import com.yx.fridgebutler.entity.BizUserStreak;
import com.yx.fridgebutler.enums.BadgeCode;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizItemAddRecordRepository;
import com.yx.fridgebutler.repository.BizItemTakeOutRecordRepository;
import com.yx.fridgebutler.repository.DailyFreshnessSnapshotRepository;
import com.yx.fridgebutler.repository.MonthlyReportRepository;
import com.yx.fridgebutler.repository.UserBadgeRepository;
import com.yx.fridgebutler.repository.UserExpRepository;
import com.yx.fridgebutler.repository.UserStreakRepository;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.service.DeepSeekService;
import com.yx.fridgebutler.service.ExpService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.BadgeUnlockInfo;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import com.yx.fridgebutler.vo.gamification.MonthlyReportRewardVO;
import com.yx.fridgebutler.vo.gamification.MonthlyReportVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MonthlyReportServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final String YEAR_MONTH = "2026-11";
    private static final Instant MONTH_START = Instant.parse("2026-10-31T16:00:00Z");
    private static final Instant MONTH_END = Instant.parse("2026-11-30T16:00:00Z");

    @Mock
    private MonthlyReportRepository monthlyReportRepository;

    @Mock
    private DailyFreshnessSnapshotRepository snapshotRepository;

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private BizItemAddRecordRepository addRecordRepository;

    @Mock
    private BizItemTakeOutRecordRepository takeOutRecordRepository;

    @Mock
    private UserExpRepository userExpRepository;

    @Mock
    private UserStreakRepository userStreakRepository;

    @Mock
    private UserBadgeRepository userBadgeRepository;

    @Mock
    private DeepSeekService deepSeekService;

    @Mock
    private ExpService expService;

    @Mock
    private AchievementSettlementService achievementSettlementService;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private MonthlyReportServiceImpl monthlyReportService;

    @Test
    void shouldGenerateReportAggregateStatisticsScaleAiEstimateAndCalculateEnvironmentalValue() {
        List<BizDailyFreshnessSnapshot> snapshots = List.of(
                snapshot(80, 1, 4),
                snapshot(100, 2, null));
        List<BizUserBadge> badges = List.of(
                badge(BadgeCode.FIRST_ITEM, Instant.parse("2026-11-15T08:00:00Z")),
                badge(BadgeCode.PROPHET, Instant.parse("2026-10-15T08:00:00Z")));
        stubGenerateBasics(snapshots, 5L, 10L, 2, 7, badges);
        BizFridge fridge = new BizFridge();
        fridge.setId(1L);
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridge));
        BizFridgeItem expiredItem = new BizFridgeItem();
        expiredItem.setItemName("牛奶");
        expiredItem.setItemNum(BigDecimal.ONE);
        expiredItem.setProductionDate(LocalDate.now().minusDays(20));
        expiredItem.setShelfLifeDays(5);
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(1L)).thenReturn(List.of(expiredItem));
        when(deepSeekService.chat(anyString(), anyString()))
                .thenReturn("{\"wastedAmount\":10.0,\"wastedKg\":1.0}");

        MonthlyReportVO result = monthlyReportService.generate(USER_ID, YEAR_MONTH);

        assertThat(result.getYearMonth()).isEqualTo(YEAR_MONTH);
        assertThat(result.getAvgScore()).isEqualTo(90);
        assertThat(result.getMaxScore()).isEqualTo(100);
        assertThat(result.getMinScore()).isEqualTo(80);
        assertThat(result.getExpiredCount()).isEqualTo(3);
        assertThat(result.getExpiringCount()).isEqualTo(4);
        assertThat(result.getWastedAmount()).isEqualByComparingTo("30.00");
        assertThat(result.getSavedKg()).isEqualByComparingTo("3.00");
        assertThat(result.getCo2Saved()).isEqualByComparingTo("7.50");
        assertThat(result.getWaterSaved()).isEqualByComparingTo("4500.00");
        assertThat(result.getItemsAdded()).isEqualTo(5);
        assertThat(result.getItemsTakenOut()).isEqualTo(10);
        assertThat(result.getLevelStart()).isEqualTo(2);
        assertThat(result.getLevelEnd()).isEqualTo(2);
        assertThat(result.getStreakMax()).isEqualTo(7);
        assertThat(result.getNewBadges()).hasSize(1);
        assertThat(result.getNewBadges().getFirst().getCode()).isEqualTo(BadgeCode.FIRST_ITEM.getCode());
        assertThat(result.isViewed()).isFalse();
        verify(deepSeekService).chat(anyString(), argThat(prompt -> prompt.contains("牛奶") && prompt.contains("3 个食材过期")));
        ArgumentCaptor<BizMonthlyReport> reportCaptor = ArgumentCaptor.forClass(BizMonthlyReport.class);
        verify(monthlyReportRepository).save(reportCaptor.capture());
        assertThat(reportCaptor.getValue().getGeneratedAt()).isNotNull();
        assertThat(reportCaptor.getValue().getUserId()).isEqualTo(USER_ID);
        verify(addRecordRepository).countByOperator_IdAndCreateTimeBetween(USER_ID, MONTH_START, MONTH_END);
        verify(takeOutRecordRepository).countByOperator_IdAndCreateTimeBetween(USER_ID, MONTH_START, MONTH_END);
    }

    @Test
    void shouldGenerateEmptyReportWithoutCallingAiWhenNothingExpired() {
        stubGenerateBasics(List.of(), 0L, 0L, 1, 0, List.of());

        MonthlyReportVO result = monthlyReportService.generate(USER_ID, YEAR_MONTH);

        assertThat(result.getAvgScore()).isZero();
        assertThat(result.getMaxScore()).isZero();
        assertThat(result.getMinScore()).isZero();
        assertThat(result.getExpiredCount()).isZero();
        assertThat(result.getWastedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.getSavedKg()).isEqualByComparingTo("0.00");
        assertThat(result.getNewBadges()).isEmpty();
        verifyNoInteractions(deepSeekService, fridgeRepository, itemRepository);
    }

    @Test
    void shouldUseDefaultWasteEstimateWhenAiFails() {
        stubGenerateBasics(List.of(snapshot(70, 2, 0)), 0L, 0L, 1, 0, List.of());
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of());
        when(deepSeekService.chat(anyString(), anyString())).thenThrow(new RuntimeException("模拟失败"));

        MonthlyReportVO result = monthlyReportService.generate(USER_ID, YEAR_MONTH);

        assertThat(result.getWastedAmount()).isEqualByComparingTo("10.00");
        assertThat(result.getExpiredCount()).isEqualTo(2);
    }

    @Test
    void shouldReturnNullWhenReportDoesNotExist() {
        when(monthlyReportRepository.findByUser_IdAndYearMonth(USER_ID, YEAR_MONTH))
                .thenReturn(Optional.empty());

        assertThat(monthlyReportService.getReport(USER_ID, YEAR_MONTH)).isNull();
    }

    @Test
    void shouldRewardFirstViewAndConvertUnlockedBadges() {
        BizMonthlyReport report = report();
        when(monthlyReportRepository.findByUser_IdAndYearMonth(USER_ID, YEAR_MONTH))
                .thenReturn(Optional.of(report));
        LevelInfoVO level = LevelInfoVO.builder().currentLevel(2).build();
        BadgeUnlockInfo badgeInfo = BadgeUnlockInfo.builder()
                .code(BadgeCode.FIRST_ITEM.getCode())
                .name(BadgeCode.FIRST_ITEM.getName())
                .expReward(BadgeCode.FIRST_ITEM.getExpReward())
                .build();
        when(achievementSettlementService.settle(USER_ID, ExpActionType.MONTHLY_REPORT))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(20)
                        .dailyExpToday(70)
                        .dailyExpLimit(150)
                        .leveledUp(true)
                        .currentLevel(2)
                        .level(level)
                        .badgesUnlocked(List.of(badgeInfo))
                        .build());

        MonthlyReportRewardVO result = monthlyReportService.markAsViewed(USER_ID, YEAR_MONTH);

        assertThat(report.getViewedAt()).isNotNull();
        verify(monthlyReportRepository).save(report);
        assertThat(result.isFirstView()).isTrue();
        assertThat(result.getExpGained()).isEqualTo(20);
        assertThat(result.getDailyExpToday()).isEqualTo(70);
        assertThat(result.isLeveledUp()).isTrue();
        assertThat(result.getLevel()).isSameAs(level);
        assertThat(result.getBadgesUnlocked()).hasSize(1);
        assertThat(result.getBadgesUnlocked().getFirst().isUnlocked()).isTrue();
        assertThat(result.getBadgesUnlocked().getFirst().getUnlockConditionDesc())
                .isEqualTo(BadgeCode.FIRST_ITEM.getUnlockConditionDesc());
    }

    @Test
    void shouldNotRewardRepeatedView() {
        BizMonthlyReport report = report();
        report.setViewedAt(Instant.parse("2026-12-01T08:00:00Z"));
        when(monthlyReportRepository.findByUser_IdAndYearMonth(USER_ID, YEAR_MONTH))
                .thenReturn(Optional.of(report));
        stubEmptyReward();

        MonthlyReportRewardVO result = monthlyReportService.markAsViewed(USER_ID, YEAR_MONTH);

        assertThat(result.isFirstView()).isFalse();
        assertThat(result.getExpGained()).isZero();
        assertThat(result.getDailyExpToday()).isEqualTo(30);
        verify(monthlyReportRepository, never()).save(any(BizMonthlyReport.class));
        verifyNoInteractions(achievementSettlementService);
    }

    @Test
    void shouldReturnEmptyRewardWhenViewedReportDoesNotExist() {
        when(monthlyReportRepository.findByUser_IdAndYearMonth(USER_ID, YEAR_MONTH))
                .thenReturn(Optional.empty());
        stubEmptyReward();

        MonthlyReportRewardVO result = monthlyReportService.markAsViewed(USER_ID, YEAR_MONTH);

        assertThat(result.isFirstView()).isFalse();
        assertThat(result.getExpGained()).isZero();
        assertThat(result.getBadgesUnlocked()).isEmpty();
        verify(monthlyReportRepository, never()).save(any(BizMonthlyReport.class));
        verifyNoInteractions(achievementSettlementService);
    }

    private void stubGenerateBasics(List<BizDailyFreshnessSnapshot> snapshots, long added, long takenOut,
                                    int level, int maxStreak, List<BizUserBadge> badges) {
        when(snapshotRepository.findByUser_IdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                USER_ID, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))).thenReturn(snapshots);
        when(addRecordRepository.countByOperator_IdAndCreateTimeBetween(USER_ID, MONTH_START, MONTH_END))
                .thenReturn(added);
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(USER_ID, MONTH_START, MONTH_END))
                .thenReturn(takenOut);
        BizUserExp userExp = new BizUserExp();
        userExp.setCurrentLevel(level);
        when(userExpRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(userExp));
        BizUserStreak streak = new BizUserStreak();
        streak.setMaxStreak(maxStreak);
        when(userStreakRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(streak));
        when(userBadgeRepository.findByUser_Id(USER_ID)).thenReturn(badges);
        when(monthlyReportRepository.findByUser_IdAndYearMonth(USER_ID, YEAR_MONTH))
                .thenReturn(Optional.empty());
    }

    private void stubEmptyReward() {
        BizUserExp userExp = new BizUserExp();
        userExp.setDailyExpToday(30);
        when(expService.getOrCreateUserExp(USER_ID)).thenReturn(userExp);
        when(expService.getDailyExpCap()).thenReturn(150);
        when(expService.getLevelInfo(USER_ID)).thenReturn(LevelInfoVO.builder().currentLevel(1).build());
    }

    private static BizDailyFreshnessSnapshot snapshot(int score, int expired, Integer expiring) {
        return BizDailyFreshnessSnapshot.builder()
                .freshnessScore(score)
                .expiredCount(expired)
                .expiring3dCount(expiring)
                .build();
    }

    private static BizUserBadge badge(BadgeCode code, Instant unlockedAt) {
        BizUserBadge badge = new BizUserBadge();
        badge.setBadgeCode(code.getCode());
        badge.setUnlockedAt(unlockedAt);
        return badge;
    }

    private static BizMonthlyReport report() {
        BizMonthlyReport report = new BizMonthlyReport();
        report.setUserId(USER_ID);
        report.setYearMonth(YEAR_MONTH);
        return report;
    }
}
