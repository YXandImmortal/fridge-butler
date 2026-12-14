package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.BizUserActionCounter;
import com.yx.fridgebutler.entity.BizUserBadge;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeCode;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizItemAddRecordRepository;
import com.yx.fridgebutler.repository.BizPurchasePlanRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.repository.UserActionCounterRepository;
import com.yx.fridgebutler.repository.UserBadgeRepository;
import com.yx.fridgebutler.service.ExpService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.vo.gamification.BadgeUnlockInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 徽章服务业务分支测试。
 * <p>重点覆盖计数器生命周期、各徽章阈值边界、连续精准采购重置、异常隔离与重复解锁保护。</p>
 * <p>注意：夜猫子/早起鸟的计数写入依赖真实时钟，因此相关用例只断言徽章解锁结果，不断言计数器写入次数。</p>
 */
@ExtendWith(MockitoExtension.class)
class BadgeServiceImplBranchTest {

    private static final Long USER_ID = 7L;
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    @Mock
    private UserBadgeRepository userBadgeRepository;

    @Mock
    private UserActionCounterRepository userActionCounterRepository;

    @Mock
    private BizItemAddRecordRepository addRecordRepository;

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private BizPurchasePlanRepository purchasePlanRepository;

    @Mock
    private ExpService expService;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private BadgeServiceImpl badgeService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(badgeService, "self", badgeService);
        lenient().when(userActionCounterRepository
                        .findByUser_IdAndCounterTypeAndCountDateIsNull(eq(USER_ID), anyString()))
                .thenReturn(Optional.empty());
    }

    // ======================== 入口守卫与异常隔离 ========================

    @Test
    void shouldReturnEmptyWhenUserIdIsNull() {
        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                null, BadgeTriggerType.ADD_ITEM, null);

        assertThat(result).isEmpty();
        verifyNoInteractions(userBadgeRepository, addRecordRepository);
        verify(userActionCounterRepository, never()).save(any(BizUserActionCounter.class));
    }

    @Test
    void shouldSwallowCounterFailureAndReturnEmptyResult() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "DATA_CENTER_VIEW")).thenThrow(new IllegalStateException("counter table down"));

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.VIEW_DATA_CENTER, null);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    @Test
    void shouldKeepAlreadyUnlockedBadgesWhenLaterSettlementFails() {
        when(addRecordRepository.countByOperator_Id(USER_ID)).thenReturn(500L);
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(eq(USER_ID), anyString())).thenReturn(false);
        doNothing().doThrow(new IllegalStateException("exp service down"))
                .when(expService).addExp(any(), any(), any(), any(), any());

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.ADD_ITEM, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.FIRST_ITEM.getCode());
        verify(userBadgeRepository, times(2)).save(any(BizUserBadge.class));
    }

    @Test
    void shouldNotLeakUnlockResultsBetweenCalls() {
        when(addRecordRepository.countByOperator_Id(USER_ID)).thenReturn(1L);
        when(fridgeRepository.countByOwner_IdAndIsDeletedFalse(USER_ID)).thenReturn(0L);
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(eq(USER_ID), anyString())).thenReturn(false);

        List<BadgeUnlockInfo> first = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.ADD_ITEM, null);
        List<BadgeUnlockInfo> second = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.CREATE_FRIDGE, null);

        assertThat(first).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.FIRST_ITEM.getCode());
        assertThat(second).isEmpty();
    }

    @Test
    void shouldDelegateCheckAndUnlockToResultMethod() {
        when(fridgeRepository.countByOwner_IdAndIsDeletedFalse(USER_ID)).thenReturn(3L);
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.FRIDGE_MASTER.getCode()))
                .thenReturn(false);

        badgeService.checkAndUnlock(USER_ID, BadgeTriggerType.CREATE_FRIDGE, null);

        verify(userBadgeRepository).save(any(BizUserBadge.class));
        verify(expService).addExp(USER_ID, ExpActionType.BADGE, 50, null, "解锁徽章：冰箱达人");
    }

    // ======================== 全局计数器 ========================

    @Test
    void shouldCreateGlobalCounterWhenMissing() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "DATA_CENTER_VIEW")).thenReturn(Optional.empty());

        badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.VIEW_DATA_CENTER, null);

        ArgumentCaptor<BizUserActionCounter> captor = ArgumentCaptor.forClass(BizUserActionCounter.class);
        verify(userActionCounterRepository).save(captor.capture());
        BizUserActionCounter saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getCounterType()).isEqualTo("DATA_CENTER_VIEW");
        assertThat(saved.getCountValue()).isEqualTo(1);
        assertThat(saved.getCountDate()).isNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
    }

    @Test
    void shouldUnlockDataMasterAtFiftyViews() {
        BizUserActionCounter counter = counter("DATA_CENTER_VIEW", 49);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "DATA_CENTER_VIEW")).thenReturn(Optional.of(counter));
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.DATA_MASTER.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.VIEW_DATA_CENTER, null);

        assertThat(counter.getCountValue()).isEqualTo(50);
        verify(userActionCounterRepository).save(counter);
        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.DATA_MASTER.getCode());
    }

    @Test
    void shouldNotUnlockDataMasterBelowFiftyViews() {
        BizUserActionCounter counter = counter("DATA_CENTER_VIEW", 48);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "DATA_CENTER_VIEW")).thenReturn(Optional.of(counter));

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.VIEW_DATA_CENTER, null);

        assertThat(counter.getCountValue()).isEqualTo(49);
        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    // ======================== 预言家（临期取出） ========================

    @Test
    void shouldCreateProphetCounterWithBatchCount() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "PROPHET"))
                .thenReturn(Optional.empty());

        badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.TAKE_OUT_EXPIRING, Map.of("count", 3));

        ArgumentCaptor<BizUserActionCounter> captor = ArgumentCaptor.forClass(BizUserActionCounter.class);
        verify(userActionCounterRepository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues())
                .anySatisfy(saved -> {
                    assertThat(saved.getCounterType()).isEqualTo("PROPHET");
                    assertThat(saved.getCountValue()).isEqualTo(3);
                });
    }

    @Test
    void shouldSkipProphetCounterWhenBatchCountNotPositive() {
        badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.TAKE_OUT_EXPIRING, Map.of("count", 0));

        verify(userActionCounterRepository, never())
                .save(argThat((BizUserActionCounter saved) -> "PROPHET".equals(saved.getCounterType())));
    }

    @Test
    void shouldIncrementProphetOnceWhenContextIsNotCountMap() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "PROPHET"))
                .thenReturn(Optional.empty());

        badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.TAKE_OUT_EXPIRING, null);

        ArgumentCaptor<BizUserActionCounter> captor = ArgumentCaptor.forClass(BizUserActionCounter.class);
        verify(userActionCounterRepository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues())
                .anySatisfy(saved -> {
                    assertThat(saved.getCounterType()).isEqualTo("PROPHET");
                    assertThat(saved.getCountValue()).isEqualTo(1);
                });
    }

    @Test
    void shouldNotUnlockProphetBelowThreshold() {
        BizUserActionCounter counter = counter("PROPHET", 8);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "PROPHET"))
                .thenReturn(Optional.of(counter));

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.TAKE_OUT_EXPIRING, null);

        assertThat(counter.getCountValue()).isEqualTo(9);
        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    // ======================== 整理专家 ========================

    @Test
    void shouldRecordOrganizeDayWhenNotYetRecordedToday() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDate(
                USER_ID, "ORGANIZE_DAY", today())).thenReturn(Optional.empty());
        when(userActionCounterRepository.countByUser_IdAndCounterType(USER_ID, "ORGANIZE_DAY")).thenReturn(1L);

        badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.ORGANIZE, null);

        ArgumentCaptor<BizUserActionCounter> captor = ArgumentCaptor.forClass(BizUserActionCounter.class);
        verify(userActionCounterRepository).save(captor.capture());
        assertThat(captor.getValue().getCounterType()).isEqualTo("ORGANIZE_DAY");
        assertThat(captor.getValue().getCountValue()).isEqualTo(1);
        assertThat(captor.getValue().getCountDate()).isEqualTo(today());
    }

    @Test
    void shouldSkipRecordingOrganizeDayWhenAlreadyRecordedToday() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDate(
                USER_ID, "ORGANIZE_DAY", today())).thenReturn(Optional.of(counter("ORGANIZE_DAY", 1)));
        when(userActionCounterRepository.countByUser_IdAndCounterType(USER_ID, "ORGANIZE_DAY")).thenReturn(1L);

        badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.ORGANIZE, null);

        verify(userActionCounterRepository, never()).save(any(BizUserActionCounter.class));
    }

    @Test
    void shouldUnlockOrganizeExpertAtFiveOrganizeDays() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDate(
                USER_ID, "ORGANIZE_DAY", today())).thenReturn(Optional.of(counter("ORGANIZE_DAY", 1)));
        when(userActionCounterRepository.countByUser_IdAndCounterType(USER_ID, "ORGANIZE_DAY")).thenReturn(5L);
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.ORGANIZE_EXPERT.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.ORGANIZE, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.ORGANIZE_EXPERT.getCode());
    }

    @Test
    void shouldNotUnlockOrganizeExpertBelowFiveDays() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDate(
                USER_ID, "ORGANIZE_DAY", today())).thenReturn(Optional.of(counter("ORGANIZE_DAY", 1)));
        when(userActionCounterRepository.countByUser_IdAndCounterType(USER_ID, "ORGANIZE_DAY")).thenReturn(4L);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.ORGANIZE, null);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    // ======================== 采购方案完成 ========================

    @Test
    void shouldIncrementSpecialCompletedCounterForSpecialSource() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "PURCHASE_PLAN_SPECIAL_COMPLETED")).thenReturn(Optional.empty());

        badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.COMPLETE_PURCHASE_PLAN,
                Map.of("source", "SPECIAL_GENERATE"));

        ArgumentCaptor<BizUserActionCounter> captor = ArgumentCaptor.forClass(BizUserActionCounter.class);
        verify(userActionCounterRepository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues())
                .anySatisfy(saved -> {
                    assertThat(saved.getCounterType()).isEqualTo("PURCHASE_PLAN_SPECIAL_COMPLETED");
                    assertThat(saved.getCountValue()).isEqualTo(1);
                });
    }

    @Test
    void shouldNotIncrementSpecialCounterForOtherSource() {
        badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.COMPLETE_PURCHASE_PLAN,
                Map.of("source", "MANUAL"));

        verify(userActionCounterRepository, never()).save(any(BizUserActionCounter.class));
    }

    @Test
    void shouldStartAccurateStreakAtOneWhenCounterMissing() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "ACCURATE_PURCHASE_STREAK")).thenReturn(Optional.empty());

        badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.COMPLETE_PURCHASE_PLAN,
                Map.of("deviation", new BigDecimal("0.05")));

        ArgumentCaptor<BizUserActionCounter> captor = ArgumentCaptor.forClass(BizUserActionCounter.class);
        verify(userActionCounterRepository).save(captor.capture());
        assertThat(captor.getValue().getCounterType()).isEqualTo("ACCURATE_PURCHASE_STREAK");
        assertThat(captor.getValue().getCountValue()).isEqualTo(1);
    }

    @Test
    void shouldContinueAccurateStreakWhenDeviationWithinTenPercent() {
        BizUserActionCounter counter = counter("ACCURATE_PURCHASE_STREAK", 4);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "ACCURATE_PURCHASE_STREAK")).thenReturn(Optional.of(counter));
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.ZERO_WASTE_SHOPPER.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.COMPLETE_PURCHASE_PLAN, Map.of("deviation", new BigDecimal("0.10")));

        assertThat(counter.getCountValue()).isEqualTo(5);
        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.ZERO_WASTE_SHOPPER.getCode());
    }

    @Test
    void shouldResetAccurateStreakWhenDeviationExceedsTenPercent() {
        BizUserActionCounter counter = counter("ACCURATE_PURCHASE_STREAK", 4);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "ACCURATE_PURCHASE_STREAK")).thenReturn(Optional.of(counter));

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.COMPLETE_PURCHASE_PLAN, Map.of("deviation", new BigDecimal("0.11")));

        assertThat(counter.getCountValue()).isZero();
        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    @Test
    void shouldResetAccurateStreakToZeroWhenCounterMissingAndDeviationHigh() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "ACCURATE_PURCHASE_STREAK")).thenReturn(Optional.empty());

        badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.COMPLETE_PURCHASE_PLAN,
                Map.of("deviation", new BigDecimal("0.50")));

        ArgumentCaptor<BizUserActionCounter> captor = ArgumentCaptor.forClass(BizUserActionCounter.class);
        verify(userActionCounterRepository).save(captor.capture());
        assertThat(captor.getValue().getCountValue()).isZero();
    }

    @Test
    void shouldSkipStreakUpdateWhenDeviationIsNotBigDecimal() {
        badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.COMPLETE_PURCHASE_PLAN,
                Map.of("deviation", "0.05"));

        verify(userActionCounterRepository, never()).save(any(BizUserActionCounter.class));
    }

    @Test
    void shouldUnlockPartyPlannerAndZeroWasteShopperAtThresholds() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "PURCHASE_PLAN_SPECIAL_COMPLETED"))
                .thenReturn(Optional.of(counter("PURCHASE_PLAN_SPECIAL_COMPLETED", 3)));
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "ACCURATE_PURCHASE_STREAK"))
                .thenReturn(Optional.of(counter("ACCURATE_PURCHASE_STREAK", 5)));
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(eq(USER_ID), anyString())).thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.COMPLETE_PURCHASE_PLAN, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.PARTY_PLANNER.getCode(), BadgeCode.ZERO_WASTE_SHOPPER.getCode());
    }

    @Test
    void shouldNotUnlockPurchasePlanBadgesBelowThresholds() {
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "PURCHASE_PLAN_SPECIAL_COMPLETED"))
                .thenReturn(Optional.of(counter("PURCHASE_PLAN_SPECIAL_COMPLETED", 2)));
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                USER_ID, "ACCURATE_PURCHASE_STREAK"))
                .thenReturn(Optional.of(counter("ACCURATE_PURCHASE_STREAK", 4)));

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.COMPLETE_PURCHASE_PLAN, null);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    // ======================== 各徽章阈值 ========================

    @Test
    void shouldUnlockFridgeMasterAtThreeFridges() {
        when(fridgeRepository.countByOwner_IdAndIsDeletedFalse(USER_ID)).thenReturn(3L);
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.FRIDGE_MASTER.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.CREATE_FRIDGE, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.FRIDGE_MASTER.getCode());
    }

    @Test
    void shouldNotUnlockFridgeMasterBelowThreeFridges() {
        when(fridgeRepository.countByOwner_IdAndIsDeletedFalse(USER_ID)).thenReturn(2L);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.CREATE_FRIDGE, null);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    @Test
    void shouldUnlockChefCookAtTenRecipeRequests() {
        BizUserActionCounter counter = counter("CHEF_COOK", 9);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "CHEF_COOK"))
                .thenReturn(Optional.of(counter));
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.CHEF_COOK.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.AI_RECIPE, null);

        assertThat(counter.getCountValue()).isEqualTo(10);
        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.CHEF_COOK.getCode());
    }

    @Test
    void shouldNotUnlockChefCookBelowTen() {
        BizUserActionCounter counter = counter("CHEF_COOK", 8);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "CHEF_COOK"))
                .thenReturn(Optional.of(counter));

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.AI_RECIPE, null);

        assertThat(counter.getCountValue()).isEqualTo(9);
        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    @Test
    void shouldUnlockBatchMasterAtTenBatchAdds() {
        BizUserActionCounter counter = counter("BATCH_ADD", 9);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "BATCH_ADD"))
                .thenReturn(Optional.of(counter));
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.BATCH_MASTER.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.BATCH_ADD_ITEM, null);

        assertThat(counter.getCountValue()).isEqualTo(10);
        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.BATCH_MASTER.getCode());
    }

    @Test
    void shouldNotUnlockBatchMasterBelowTen() {
        BizUserActionCounter counter = counter("BATCH_ADD", 8);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "BATCH_ADD"))
                .thenReturn(Optional.of(counter));

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.BATCH_ADD_ITEM, null);

        assertThat(counter.getCountValue()).isEqualTo(9);
        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    @Test
    void shouldUnlockFirstPurchasePlanWhenPlanExists() {
        when(purchasePlanRepository.countByUser_Id(USER_ID)).thenReturn(1L);
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.FIRST_PURCHASE_PLAN.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.CREATE_PURCHASE_PLAN, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.FIRST_PURCHASE_PLAN.getCode());
    }

    @Test
    void shouldNotUnlockFirstPurchasePlanWhenNoPlan() {
        when(purchasePlanRepository.countByUser_Id(USER_ID)).thenReturn(0L);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.CREATE_PURCHASE_PLAN, null);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    @Test
    void shouldUnlockSecurityExpertOnBindEmail() {
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.SECURITY_EXPERT.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.BIND_EMAIL, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.SECURITY_EXPERT.getCode());
        verify(notificationService).createSystemNotification(eq(USER_ID), anyString(), anyString(), eq("NONE"));
    }

    @Test
    void shouldUnlockGuideCompleteOnCompleteGuide() {
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.GUIDE_COMPLETE.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.COMPLETE_GUIDE, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.GUIDE_COMPLETE.getCode());
    }

    @Test
    void shouldUnlockZeroWasteAtThirtyDayStreak() {
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.ZERO_WASTE.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.STREAK_CHECK, 30);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.ZERO_WASTE.getCode());
    }

    @Test
    void shouldUnlockBothStreakBadgesAtNinetyDayStreak() {
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(eq(USER_ID), anyString())).thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.STREAK_CHECK, 90);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.ZERO_WASTE.getCode(), BadgeCode.STREAK_GUARDIAN.getCode());
    }

    @Test
    void shouldNotUnlockStreakBadgesWhenContextIsNotInteger() {
        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.STREAK_CHECK, "30");

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    @Test
    void shouldUnlockPerfectFreshnessAtHundredScore() {
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.PERFECT_FRESHNESS.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.FRESHNESS_SCORE, 100);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.PERFECT_FRESHNESS.getCode());
    }

    @Test
    void shouldNotUnlockPerfectFreshnessBelowHundred() {
        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.FRESHNESS_SCORE, 99);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    @Test
    void shouldUnlockAiFriendAtHundredChats() {
        BizUserActionCounter counter = counter("AI_FRIEND", 99);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "AI_FRIEND"))
                .thenReturn(Optional.of(counter));
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.AI_FRIEND.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.AI_CHAT, null);

        assertThat(counter.getCountValue()).isEqualTo(100);
        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.AI_FRIEND.getCode());
    }

    @Test
    void shouldUnlockNightOwlAtFiveNightOperations() {
        when(addRecordRepository.countByOperator_Id(USER_ID)).thenReturn(0L);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "NIGHT_OWL"))
                .thenReturn(Optional.of(counter("NIGHT_OWL", 5)));
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.NIGHT_OWL.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.ADD_ITEM, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.NIGHT_OWL.getCode());
    }

    @Test
    void shouldUnlockEarlyBirdAtFiveEarlyOperations() {
        when(addRecordRepository.countByOperator_Id(USER_ID)).thenReturn(0L);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "EARLY_BIRD"))
                .thenReturn(Optional.of(counter("EARLY_BIRD", 5)));
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.EARLY_BIRD.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.ADD_ITEM, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.EARLY_BIRD.getCode());
    }

    @Test
    void shouldUnlockDiamondButlerAtFiveHundredItems() {
        when(addRecordRepository.countByOperator_Id(USER_ID)).thenReturn(500L);
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(eq(USER_ID), anyString())).thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.ADD_ITEM, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.FIRST_ITEM.getCode(), BadgeCode.DIAMOND_BUTLER.getCode());
    }

    @Test
    void shouldNotUnlockFirstItemWhenNoAddRecords() {
        when(addRecordRepository.countByOperator_Id(USER_ID)).thenReturn(0L);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.ADD_ITEM, null);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    // ======================== 周年用户 ========================

    @Test
    void shouldUnlockAnniversaryFromContextUser() {
        SysUser user = SysUser.builder().id(USER_ID)
                .createTime(Instant.now().minus(400, ChronoUnit.DAYS)).build();
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.ANNIVERSARY.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.LOGIN, user);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.ANNIVERSARY.getCode());
    }

    @Test
    void shouldNotUnlockAnniversaryBeforeOneYear() {
        SysUser user = SysUser.builder().id(USER_ID)
                .createTime(Instant.now().minus(100, ChronoUnit.DAYS)).build();

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.LOGIN, user);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    @Test
    void shouldLoadUserFromRepositoryWhenContextMissing() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(Optional.of(
                SysUser.builder().id(USER_ID).createTime(Instant.now().minus(400, ChronoUnit.DAYS)).build()));
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.ANNIVERSARY.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.LOGIN, null);

        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.ANNIVERSARY.getCode());
    }

    @Test
    void shouldSkipAnniversaryWhenUserMissing() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(Optional.empty());

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.LOGIN, null);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    @Test
    void shouldSkipAnniversaryWhenCreateTimeMissing() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(Optional.of(
                SysUser.builder().id(USER_ID).build()));

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.LOGIN, null);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
    }

    // ======================== 解锁保护 ========================

    @Test
    void shouldNotUnlockAlreadyUnlockedBadgeInCheckChain() {
        when(addRecordRepository.countByOperator_Id(USER_ID)).thenReturn(1L);
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.FIRST_ITEM.getCode()))
                .thenReturn(true);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.ADD_ITEM, null);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
        verifyNoInteractions(expService, notificationService);
    }

    @Test
    void shouldUnlockBadgeOutsideCheckChainWithoutCollecting() {
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.FIRST_ITEM.getCode()))
                .thenReturn(false);

        badgeService.unlockBadge(USER_ID, BadgeCode.FIRST_ITEM);

        verify(userBadgeRepository).save(any(BizUserBadge.class));
        verify(notificationService).createSystemNotification(eq(USER_ID), anyString(), anyString(), eq("NONE"));
        verify(expService).addExp(USER_ID, ExpActionType.BADGE, 50, null, "解锁徽章：初出茅庐");
    }

    @Test
    void shouldUnlockBadgeWithNotificationAndBypassDailyCap() {
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.FIRST_ITEM.getCode()))
                .thenReturn(false);

        badgeService.unlockBadge(USER_ID, BadgeCode.FIRST_ITEM, true);

        verify(notificationService).createSystemNotification(eq(USER_ID), anyString(), anyString(), eq("NONE"));
        verify(expService).addExpBypassDailyCap(USER_ID, ExpActionType.BADGE, 50, null, "解锁徽章：初出茅庐");
        verify(expService, never()).addExp(any(), any(), any(), any(), any());
    }

    @Test
    void shouldReturnHasBadgeResult() {
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.FIRST_ITEM.getCode()))
                .thenReturn(true);

        assertThat(badgeService.hasBadge(USER_ID, BadgeCode.FIRST_ITEM)).isTrue();
    }

    // ======================== 测试夹具 ========================

    private static LocalDate today() {
        return LocalDate.now(SHANGHAI);
    }

    private static BizUserActionCounter counter(String type, int value) {
        BizUserActionCounter counter = new BizUserActionCounter();
        counter.setUserId(USER_ID);
        counter.setCounterType(type);
        counter.setCountValue(value);
        return counter;
    }
}
