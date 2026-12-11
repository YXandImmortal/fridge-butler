package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.BizUserExp;
import com.yx.fridgebutler.enums.BadgeCode;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.service.BadgeService;
import com.yx.fridgebutler.service.ExpService;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.BadgeTriggerRequest;
import com.yx.fridgebutler.vo.gamification.BadgeUnlockInfo;
import com.yx.fridgebutler.vo.gamification.ExpActionRequest;
import com.yx.fridgebutler.vo.gamification.ExpGainResult;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AchievementSettlementServiceImplTest {

    private static final Long USER_ID = 7L;

    @Mock
    private ExpService expService;

    @Mock
    private BadgeService badgeService;

    @InjectMocks
    private AchievementSettlementServiceImpl settlementService;

    @BeforeEach
    void setUp() {
        when(expService.getOrCreateUserExp(USER_ID)).thenReturn(userExp(1));
    }

    @Test
    void shouldAccumulateDirectExpAndUseLatestDailySnapshot() {
        when(expService.getDailyExpCap()).thenReturn(150);
        when(expService.addExpWithResult(USER_ID, ExpActionType.ADD_ITEM, 10, 11L, "首次入库"))
                .thenReturn(expGain(10, 60, 150));
        when(expService.addExpWithResult(USER_ID, ExpActionType.CONSUME_EXPIRING, 20, 12L, "取出食材"))
                .thenReturn(expGain(20, 120, 200));
        when(expService.getLevelInfo(USER_ID)).thenReturn(level(1));

        AchievementSettlementResult result = settlementService.settle(USER_ID, List.of(
                new ExpActionRequest(ExpActionType.ADD_ITEM, 10, 11L, "首次入库"),
                new ExpActionRequest(ExpActionType.CONSUME_EXPIRING, 20, 12L, "取出食材")
        ), List.of());

        assertThat(result.getExpGained()).isEqualTo(30);
        assertThat(result.getBadgeExpTotal()).isZero();
        assertThat(result.getTotalExpGained()).isEqualTo(30);
        assertThat(result.getDailyExpToday()).isEqualTo(120);
        assertThat(result.getDailyExpLimit()).isEqualTo(200);
        assertThat(result.getCurrentLevel()).isEqualTo(1);
        assertThat(result.isLeveledUp()).isFalse();
        assertThat(result.getBadgesUnlocked()).isEmpty();
    }

    @Test
    void shouldDeduplicateBadgeRewardsAndDetectLevelUp() {
        Map<String, Object> context = Map.of("count", 2);
        BadgeUnlockInfo firstItem = badge(BadgeCode.FIRST_ITEM);
        when(expService.getDailyExpCap()).thenReturn(150);
        when(badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.ADD_ITEM, null))
                .thenReturn(List.of(firstItem, badge(BadgeCode.FIRST_ITEM)));
        when(badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.TAKE_OUT_EXPIRING, context))
                .thenReturn(List.of(badge(BadgeCode.SECURITY_EXPERT)));
        when(expService.getLevelInfo(USER_ID)).thenReturn(level(2));

        AchievementSettlementResult result = settlementService.settle(USER_ID, List.of(), List.of(
                new BadgeTriggerRequest(BadgeTriggerType.ADD_ITEM),
                new BadgeTriggerRequest(BadgeTriggerType.TAKE_OUT_EXPIRING, context)
        ));

        assertThat(result.getBadgesUnlocked())
                .extracting(BadgeUnlockInfo::getCode)
                .containsExactlyInAnyOrder(BadgeCode.FIRST_ITEM.getCode(), BadgeCode.SECURITY_EXPERT.getCode());
        assertThat(result.getBadgeExpTotal()).isEqualTo(100);
        assertThat(result.getTotalExpGained()).isEqualTo(100);
        assertThat(result.getCurrentLevel()).isEqualTo(2);
        assertThat(result.isLeveledUp()).isTrue();
    }

    @Test
    void shouldForwardFourArgumentOverloadWithBadgeContext() {
        Object context = Map.of("source", "TEST");
        when(expService.getDailyExpCap()).thenReturn(150);
        when(expService.addExpWithResult(USER_ID, ExpActionType.AI_CHAT, null, null, null))
                .thenReturn(expGain(2, 20, 150));
        when(badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.AI_CHAT, context))
                .thenReturn(List.of());
        when(expService.getLevelInfo(USER_ID)).thenReturn(level(1));

        AchievementSettlementResult result = settlementService.settle(
                USER_ID, ExpActionType.AI_CHAT, BadgeTriggerType.AI_CHAT, context);

        assertThat(result.getExpGained()).isEqualTo(2);
        assertThat(result.getDailyExpToday()).isEqualTo(20);
        verify(badgeService).checkAndUnlockWithResult(USER_ID, BadgeTriggerType.AI_CHAT, context);
    }

    @Test
    void shouldSettleBadgesOnlyWithoutGrantingDirectExp() {
        when(expService.getDailyExpCap()).thenReturn(150);
        when(badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.BIND_EMAIL, null))
                .thenReturn(List.of(badge(BadgeCode.SECURITY_EXPERT)));
        when(expService.getLevelInfo(USER_ID)).thenReturn(level(1));

        AchievementSettlementResult result = settlementService.settleBadgesOnly(
                USER_ID, List.of(new BadgeTriggerRequest(BadgeTriggerType.BIND_EMAIL)));

        assertThat(result.getExpGained()).isZero();
        assertThat(result.getBadgeExpTotal()).isEqualTo(50);
        assertThat(result.getTotalExpGained()).isEqualTo(50);
        verify(expService, never()).addExpWithResult(any(), any(), any(), any(), any());
    }

    @Test
    void shouldHandleNullAndEmptySettlementRequests() {
        when(expService.getDailyExpCap()).thenReturn(150);
        when(expService.getLevelInfo(USER_ID)).thenReturn(level(1));

        AchievementSettlementResult result = settlementService.settle(
                USER_ID, (List<ExpActionRequest>) null, (List<BadgeTriggerRequest>) null);

        assertThat(result.getExpGained()).isZero();
        assertThat(result.getBadgeExpTotal()).isZero();
        assertThat(result.getTotalExpGained()).isZero();
        assertThat(result.getDailyExpToday()).isZero();
        assertThat(result.getDailyExpLimit()).isEqualTo(150);
        assertThat(result.getBadgesUnlocked()).isEmpty();
        verify(expService, never()).addExpWithResult(any(), any(), any(), any(), any());
        verify(badgeService, never()).checkAndUnlockWithResult(any(), any(), any());
    }

    private static BizUserExp userExp(int level) {
        BizUserExp userExp = new BizUserExp();
        userExp.setCurrentLevel(level);
        return userExp;
    }

    private static ExpGainResult expGain(int gained, int dailyExp, int dailyLimit) {
        return ExpGainResult.builder()
                .expGained(gained)
                .dailyExpToday(dailyExp)
                .dailyExpLimit(dailyLimit)
                .currentLevel(1)
                .build();
    }

    private static LevelInfoVO level(int currentLevel) {
        return LevelInfoVO.builder().currentLevel(currentLevel).build();
    }

    private static BadgeUnlockInfo badge(BadgeCode badgeCode) {
        return BadgeUnlockInfo.builder()
                .code(badgeCode.getCode())
                .name(badgeCode.getName())
                .expReward(badgeCode.getExpReward())
                .build();
    }
}
