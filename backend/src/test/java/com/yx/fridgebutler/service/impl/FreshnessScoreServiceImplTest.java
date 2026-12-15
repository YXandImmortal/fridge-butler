package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.BizDailyFreshnessSnapshot;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeCapacityRate;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.repository.BizFridgeCapacityRateRepository;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizItemAddRecordRepository;
import com.yx.fridgebutler.repository.BizItemTakeOutRecordRepository;
import com.yx.fridgebutler.repository.DailyFreshnessSnapshotRepository;
import com.yx.fridgebutler.repository.UserExpLogRepository;
import com.yx.fridgebutler.service.BadgeService;
import com.yx.fridgebutler.service.ExpService;
import com.yx.fridgebutler.service.FreshnessScoreService;
import com.yx.fridgebutler.vo.gamification.FreshnessScoreVO;
import com.yx.fridgebutler.vo.gamification.HeatmapDayVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FreshnessScoreServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final Long FRIDGE_ID = 20L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private BizFridgeCapacityRateRepository capacityRateRepository;

    @Mock
    private BizItemTakeOutRecordRepository takeOutRecordRepository;

    @Mock
    private BizItemAddRecordRepository addRecordRepository;

    @Mock
    private DailyFreshnessSnapshotRepository snapshotRepository;

    @Mock
    private UserExpLogRepository userExpLogRepository;

    @Mock
    private ExpService expService;

    @Mock
    private BadgeService badgeService;

    @Mock
    private FreshnessScoreService self;

    @InjectMocks
    private FreshnessScoreServiceImpl freshnessScoreService;

    @Test
    void shouldSkipCalculationWhenNoValidItemsExist() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(USER_ID, Sort.unsorted()))
                .thenReturn(List.of(BizFridge.builder().id(FRIDGE_ID).build()));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID))
                .thenReturn(List.of(BizFridgeItem.builder().build()));

        FreshnessScoreVO result = freshnessScoreService.calculate(USER_ID);

        assertThat(result.getScore()).isEqualTo(-1);
        assertThat(result.getGrade()).isEqualTo("-");
        verify(snapshotRepository, never()).save(any(BizDailyFreshnessSnapshot.class));
        verifyNoInteractions(expService, badgeService);
    }

    @Test
    void shouldCalculateWeightedScoreAndSaveSnapshotWithRewards() {
        LocalDate today = LocalDate.now(ZONE);
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(USER_ID, Sort.unsorted()))
                .thenReturn(List.of(BizFridge.builder().id(FRIDGE_ID).build()));
        List<BizFridgeItem> items = List.of(
                item("新鲜牛奶", today, 10),
                item("过期牛奶", today.minusDays(10), 5)
        );
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(items);
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(
                eq(USER_ID), any(), any())).thenReturn(5L);
        when(addRecordRepository.countByOperator_IdAndCreateTimeBetween(
                eq(USER_ID), any(), any())).thenReturn(10L);
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID)))
                .thenReturn(List.of(BizFridgeCapacityRate.builder().rate(70).build()));
        when(snapshotRepository.findByUser_IdAndSnapshotDate(USER_ID, today))
                .thenReturn(Optional.empty());
        when(snapshotRepository.countByUser_IdAndScoreGrade(USER_ID, "C")).thenReturn(0L);
        when(userExpLogRepository.countByUser_IdAndActionTypeAndCreatedAtBetween(
                eq(USER_ID), eq(ExpActionType.SCORE_BREAKTHROUGH.name()), any(), any()))
                .thenReturn(0L);

        FreshnessScoreVO result = freshnessScoreService.calculate(USER_ID);

        assertThat(result.getScore()).isEqualTo(65);
        assertThat(result.getGrade()).isEqualTo("C");
        assertThat(result.getFreshnessScore()).isEqualTo(50.0);
        assertThat(result.getTurnoverScore()).isCloseTo(83.33, org.assertj.core.data.Offset.offset(0.01));
        assertThat(result.getExpiredControlScore()).isEqualTo(50.0);
        assertThat(result.getCapacityScore()).isEqualTo(100.0);
        org.mockito.ArgumentCaptor<BizDailyFreshnessSnapshot> captor =
                org.mockito.ArgumentCaptor.forClass(BizDailyFreshnessSnapshot.class);
        verify(snapshotRepository).save(captor.capture());
        BizDailyFreshnessSnapshot snapshot = captor.getValue();
        assertThat(snapshot.getFreshnessScore()).isEqualTo(65);
        assertThat(snapshot.getScoreGrade()).isEqualTo("C");
        assertThat(snapshot.getItemCount()).isEqualTo(2);
        assertThat(snapshot.getExpiredCount()).isEqualTo(1);
        assertThat(snapshot.getHasExpired()).isEqualTo((byte) 1);
        assertThat(snapshot.getCapacityRateAvg()).isEqualByComparingTo("70.00");
        verify(expService).addExp(eq(USER_ID), eq(ExpActionType.SCORE_BREAKTHROUGH),
                eq(30), eq(null), eq("保鲜评分首次达到 C 级（65 分）"));
        verify(badgeService).checkAndUnlock(USER_ID, BadgeTriggerType.FRESHNESS_SCORE, 65);
    }

    @Test
    void shouldReturnExistingTodaySnapshotWithoutRecalculation() {
        LocalDate today = LocalDate.now(ZONE);
        BizDailyFreshnessSnapshot snapshot = BizDailyFreshnessSnapshot.builder()
                .freshnessScore(80)
                .scoreGrade("A")
                .freshnessScoreFreshness(BigDecimal.valueOf(90))
                .freshnessScoreTurnover(BigDecimal.valueOf(80))
                .freshnessScoreExpired(BigDecimal.valueOf(70))
                .freshnessScoreCapacity(BigDecimal.valueOf(100))
                .build();
        when(snapshotRepository.findByUser_IdAndSnapshotDate(USER_ID, today))
                .thenReturn(Optional.of(snapshot));

        FreshnessScoreVO result = freshnessScoreService.getTodayScore(USER_ID);

        assertThat(result.getScore()).isEqualTo(80);
        assertThat(result.getGrade()).isEqualTo("A");
        assertThat(result.getFreshnessScore()).isEqualTo(90.0);
        assertThat(result.getTurnoverScore()).isEqualTo(80.0);
        assertThat(result.getExpiredControlScore()).isEqualTo(70.0);
        verify(self, never()).calculate(USER_ID);
    }

    @Test
    void shouldFillHeatmapMissingDatesAndRespectGradeThresholds() {
        LocalDate today = LocalDate.now(ZONE);
        BizDailyFreshnessSnapshot yesterday = BizDailyFreshnessSnapshot.builder()
                .snapshotDate(today.minusDays(1))
                .freshnessScore(85)
                .scoreGrade("A")
                .hasExpired((byte) 0)
                .build();
        when(snapshotRepository.findByUser_IdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                USER_ID, today.minusDays(1), today)).thenReturn(List.of(yesterday));

        List<HeatmapDayVO> result = freshnessScoreService.getHeatmap(USER_ID, 2);

        assertThat(result).hasSize(2);
        assertThat(result.getFirst().getScore()).isEqualTo(85);
        assertThat(result.getFirst().getGrade()).isEqualTo("A");
        assertThat(result.getLast().getScore()).isEqualTo(-1);
        assertThat(result.getLast().getGrade()).isEqualTo("-");
        assertThat(freshnessScoreService.getScoreGrade(90)).isEqualTo("S");
        assertThat(freshnessScoreService.getScoreGrade(80)).isEqualTo("A");
        assertThat(freshnessScoreService.getScoreGrade(70)).isEqualTo("B");
        assertThat(freshnessScoreService.getScoreGrade(60)).isEqualTo("C");
        assertThat(freshnessScoreService.getScoreGrade(59)).isEqualTo("D");
    }

    @Test
    void shouldUseProvidedSnapshotDateWhenCalculating() {
        LocalDate fixedDate = LocalDate.of(2026, 1, 15);
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(USER_ID, Sort.unsorted()))
                .thenReturn(List.of(BizFridge.builder().id(FRIDGE_ID).build()));
        List<BizFridgeItem> items = List.of(
                item("新鲜牛奶", fixedDate, 10),
                item("过期牛奶", fixedDate.minusDays(10), 5)
        );
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(items);
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(
                eq(USER_ID), any(), any())).thenReturn(5L);
        when(addRecordRepository.countByOperator_IdAndCreateTimeBetween(
                eq(USER_ID), any(), any())).thenReturn(10L);
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID)))
                .thenReturn(List.of(BizFridgeCapacityRate.builder().rate(70).build()));
        when(snapshotRepository.findByUser_IdAndSnapshotDate(USER_ID, fixedDate))
                .thenReturn(Optional.empty());
        when(snapshotRepository.countByUser_IdAndScoreGrade(USER_ID, "C")).thenReturn(0L);
        when(userExpLogRepository.countByUser_IdAndActionTypeAndCreatedAtBetween(
                eq(USER_ID), eq(ExpActionType.SCORE_BREAKTHROUGH.name()), any(), any()))
                .thenReturn(0L);

        FreshnessScoreVO result = freshnessScoreService.calculate(USER_ID, fixedDate);

        assertThat(result.getScore()).isEqualTo(65);
        org.mockito.ArgumentCaptor<BizDailyFreshnessSnapshot> captor =
                org.mockito.ArgumentCaptor.forClass(BizDailyFreshnessSnapshot.class);
        verify(snapshotRepository).save(captor.capture());
        assertThat(captor.getValue().getSnapshotDate()).isEqualTo(fixedDate);
    }

    private BizFridgeItem item(String name, LocalDate productionDate, int shelfLifeDays) {
        return BizFridgeItem.builder()
                .itemName(name)
                .productionDate(productionDate)
                .shelfLifeDays(shelfLifeDays)
                .build();
    }
}
