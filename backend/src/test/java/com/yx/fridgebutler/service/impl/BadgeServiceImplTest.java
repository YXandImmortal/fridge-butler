package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.BizUserActionCounter;
import com.yx.fridgebutler.entity.BizUserBadge;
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
import com.yx.fridgebutler.vo.gamification.BadgeVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BadgeServiceImplTest {

    private static final Long USER_ID = 7L;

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
    }

    @Test
    void shouldUnlockFirstItemAndReturnUnlockInfo() {
        when(addRecordRepository.countByOperator_Id(USER_ID)).thenReturn(1L);
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.FIRST_ITEM.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.ADD_ITEM, null);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getCode()).isEqualTo(BadgeCode.FIRST_ITEM.getCode());
        assertThat(result.getFirst().getExpReward()).isEqualTo(50);
        ArgumentCaptor<BizUserBadge> captor = ArgumentCaptor.forClass(BizUserBadge.class);
        verify(userBadgeRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(captor.getValue().getBadgeCode()).isEqualTo(BadgeCode.FIRST_ITEM.getCode());
        assertThat(captor.getValue().getUnlockedAt()).isNotNull();
        verify(notificationService).createSystemNotification(
                eq(USER_ID), anyString(), anyString(), eq("NONE"));
        verify(expService).addExp(USER_ID, ExpActionType.BADGE, 50, null, "解锁徽章：初出茅庐");
    }

    @Test
    void shouldSkipDuplicateUnlockWithoutSavingNotifyingOrGrantingExp() {
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.FIRST_ITEM.getCode()))
                .thenReturn(true);

        badgeService.unlockBadge(USER_ID, BadgeCode.FIRST_ITEM);

        verify(userBadgeRepository, never()).save(any(BizUserBadge.class));
        verify(notificationService, never()).createSystemNotification(any(), any(), any(), any());
        verify(expService, never()).addExp(any(), any(), any(), any(), any());
        verify(expService, never()).addExpBypassDailyCap(any(), any(), any(), any(), any());
    }

    @Test
    void shouldSilentlyUnlockAndBypassDailyExpCap() {
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.SECURITY_EXPERT.getCode()))
                .thenReturn(false);

        badgeService.unlockBadge(USER_ID, BadgeCode.SECURITY_EXPERT, false);

        verify(userBadgeRepository).save(any(BizUserBadge.class));
        verify(notificationService, never()).createSystemNotification(any(), any(), any(), any());
        verify(expService).addExpBypassDailyCap(
                USER_ID, ExpActionType.BADGE, 50, null, "解锁徽章：安全达人");
        verify(expService, never()).addExp(any(), any(), any(), any(), any());
    }

    @Test
    void shouldAccumulateExpiringTakeOutCountAndUnlockProphetAtThreshold() {
        BizUserActionCounter counter = counter("PROPHET", 2);
        when(userActionCounterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(USER_ID, "PROPHET"))
                .thenReturn(Optional.of(counter));
        when(userBadgeRepository.existsByUser_IdAndBadgeCode(USER_ID, BadgeCode.PROPHET.getCode()))
                .thenReturn(false);

        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(
                USER_ID, BadgeTriggerType.TAKE_OUT_EXPIRING, Map.of("count", 8));

        assertThat(counter.getCountValue()).isEqualTo(10);
        verify(userActionCounterRepository).save(counter);
        assertThat(result).extracting(BadgeUnlockInfo::getCode)
                .containsExactly(BadgeCode.PROPHET.getCode());
        verify(expService).addExp(USER_ID, ExpActionType.BADGE, 50, null, "解锁徽章：预言家");
    }

    @Test
    void shouldMergeUnlockedRecordsWithAllBadgeDefinitions() {
        Instant unlockedAt = Instant.parse("2026-12-10T08:00:00Z");
        BizUserBadge unlocked = new BizUserBadge();
        unlocked.setUserId(USER_ID);
        unlocked.setBadgeCode(BadgeCode.FIRST_ITEM.getCode());
        unlocked.setUnlockedAt(unlockedAt);
        when(userBadgeRepository.findByUser_Id(USER_ID)).thenReturn(List.of(unlocked));

        List<BadgeVO> result = badgeService.getUserBadges(USER_ID);

        assertThat(result).hasSize(BadgeCode.values().length);
        BadgeVO firstItem = findBadge(result, BadgeCode.FIRST_ITEM);
        assertThat(firstItem.isUnlocked()).isTrue();
        assertThat(firstItem.getUnlockedAt()).isEqualTo(unlockedAt);
        assertThat(firstItem.getName()).isEqualTo(BadgeCode.FIRST_ITEM.getName());
        assertThat(firstItem.getExpReward()).isEqualTo(BadgeCode.FIRST_ITEM.getExpReward());
        BadgeVO prophet = findBadge(result, BadgeCode.PROPHET);
        assertThat(prophet.isUnlocked()).isFalse();
        assertThat(prophet.getUnlockedAt()).isNull();
        assertThat(prophet.getDescription()).isEqualTo(BadgeCode.PROPHET.getDescription());
    }

    @Test
    void shouldIgnoreInvalidTriggerRequest() {
        List<BadgeUnlockInfo> result = badgeService.checkAndUnlockWithResult(USER_ID, null, null);

        assertThat(result).isEmpty();
        verify(userBadgeRepository, never()).existsByUser_IdAndBadgeCode(any(), anyString());
        verify(userActionCounterRepository, never()).save(any(BizUserActionCounter.class));
    }

    private static BadgeVO findBadge(List<BadgeVO> badges, BadgeCode code) {
        return badges.stream()
                .filter(badge -> code.getCode().equals(badge.getCode()))
                .findFirst()
                .orElseThrow();
    }

    private static BizUserActionCounter counter(String type, int value) {
        BizUserActionCounter counter = new BizUserActionCounter();
        counter.setUserId(USER_ID);
        counter.setCounterType(type);
        counter.setCountValue(value);
        return counter;
    }
}
