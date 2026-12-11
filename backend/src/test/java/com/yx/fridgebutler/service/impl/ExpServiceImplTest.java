package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.BizUserExp;
import com.yx.fridgebutler.entity.BizUserExpLog;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.repository.UserExpLogRepository;
import com.yx.fridgebutler.repository.UserExpRepository;
import com.yx.fridgebutler.service.ExpService;
import com.yx.fridgebutler.vo.gamification.ExpGainResult;
import com.yx.fridgebutler.vo.gamification.ExpLogVO;
import com.yx.fridgebutler.vo.gamification.LevelIconsVO;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private UserExpRepository userExpRepository;

    @Mock
    private UserExpLogRepository userExpLogRepository;

    @Mock
    private ExpService self;

    @InjectMocks
    private ExpServiceImpl expService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(expService, "dailyExpCap", 150);
        ReflectionTestUtils.setField(expService, "aiChatDailyLimit", 3);
    }

    @Test
    void shouldCreateExpRecordAndSaveDefaultGainLog() {
        when(userExpRepository.findByUser_Id(USER_ID)).thenReturn(Optional.empty());
        when(userExpRepository.save(any(BizUserExp.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userExpLogRepository.countByUser_IdAndActionTypeAndCreatedAtBetween(
                eq(USER_ID), eq(ExpActionType.ADD_ITEM.name()), any(), any())).thenReturn(0L);

        ExpGainResult result = expService.addExpWithResult(
                USER_ID, ExpActionType.ADD_ITEM, null, 99L, "添加牛奶");

        assertThat(result.getExpGained()).isEqualTo(3);
        assertThat(result.getDailyExpToday()).isEqualTo(3);
        assertThat(result.getDailyExpLimit()).isEqualTo(150);
        assertThat(result.getCurrentLevel()).isEqualTo(1);
        ArgumentCaptor<BizUserExp> expCaptor = ArgumentCaptor.forClass(BizUserExp.class);
        verify(userExpRepository, org.mockito.Mockito.times(2)).save(expCaptor.capture());
        assertThat(expCaptor.getAllValues().getLast().getCurrentExp()).isEqualTo(3);
        assertThat(expCaptor.getAllValues().getLast().getTotalExp()).isEqualTo(3);
        assertThat(expCaptor.getAllValues().getLast().getDailyExpDate()).isEqualTo(LocalDate.now(ZONE));
        ArgumentCaptor<BizUserExpLog> logCaptor = ArgumentCaptor.forClass(BizUserExpLog.class);
        verify(userExpLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getActionType()).isEqualTo("ADD_ITEM");
        assertThat(logCaptor.getValue().getActionDesc()).isEqualTo("添加牛奶");
        assertThat(logCaptor.getValue().getRelatedId()).isEqualTo(99L);
        assertThat(logCaptor.getValue().getExpGained()).isEqualTo(3);
        assertThat(logCaptor.getValue().getExpBalance()).isEqualTo(3);
    }

    @Test
    void shouldTruncateGainAtDailyCapAndLevelUp() {
        BizUserExp userExp = userExp(1, 95, 95, 145);
        when(userExpRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(userExp));

        ExpGainResult result = expService.addExpWithResult(
                USER_ID, ExpActionType.BADGE, 10, null, null);

        assertThat(result.getExpGained()).isEqualTo(5);
        assertThat(result.getDailyExpToday()).isEqualTo(150);
        assertThat(result.isLeveledUp()).isTrue();
        assertThat(result.getCurrentLevel()).isEqualTo(2);
        assertThat(userExp.getCurrentExp()).isZero();
        assertThat(userExp.getTotalExp()).isEqualTo(100);
        assertThat(expService.getDailyExpCap()).isEqualTo(150);
    }

    @Test
    void shouldSkipGainWhenDailyCapAlreadyReached() {
        BizUserExp userExp = userExp(1, 20, 20, 150);
        when(userExpRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(userExp));

        ExpGainResult result = expService.addExpWithResult(
                USER_ID, ExpActionType.BADGE, 50, null, null);

        assertThat(result.getExpGained()).isZero();
        assertThat(userExp.getCurrentExp()).isEqualTo(20);
        verify(userExpRepository, never()).save(any(BizUserExp.class));
        verify(userExpLogRepository, never()).save(any(BizUserExpLog.class));
    }

    @Test
    void shouldSkipOneTimeActionWhenHistoryExists() {
        BizUserExp userExp = userExp(1, 0, 0, 0);
        when(userExpRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(userExp));
        when(userExpLogRepository.countByUser_IdAndActionType(USER_ID, "BIND_EMAIL"))
                .thenReturn(1L);

        ExpGainResult result = expService.addExpWithResult(
                USER_ID, ExpActionType.BIND_EMAIL, null, null, null);

        assertThat(result.getExpGained()).isZero();
        verify(userExpRepository, never()).save(any(BizUserExp.class));
        verify(userExpLogRepository, never()).save(any(BizUserExpLog.class));
    }

    @Test
    void shouldHonorConfiguredAiChatDailyLimit() {
        BizUserExp userExp = userExp(1, 0, 0, 0);
        ReflectionTestUtils.setField(expService, "aiChatDailyLimit", 2);
        when(userExpRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(userExp));
        when(userExpLogRepository.countByUser_IdAndActionTypeAndCreatedAtBetween(
                eq(USER_ID), eq("AI_CHAT"), any(), any())).thenReturn(2L);

        ExpGainResult result = expService.addExpWithResult(
                USER_ID, ExpActionType.AI_CHAT, null, null, null);

        assertThat(result.getExpGained()).isZero();
        verify(userExpRepository, never()).save(any(BizUserExp.class));
        verify(userExpLogRepository, never()).save(any(BizUserExpLog.class));
    }

    @Test
    void shouldBypassDailyCapAndLevelUpAcrossMultipleLevels() {
        BizUserExp userExp = userExp(1, 0, 0, 150);
        when(userExpRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(userExp));

        expService.addExpBypassDailyCap(USER_ID, ExpActionType.BADGE, 350, 88L, "历史补发");

        assertThat(userExp.getCurrentLevel()).isEqualTo(3);
        assertThat(userExp.getCurrentExp()).isEqualTo(50);
        assertThat(userExp.getTotalExp()).isEqualTo(350);
        assertThat(userExp.getDailyExpToday()).isEqualTo(150);
        ArgumentCaptor<BizUserExpLog> logCaptor = ArgumentCaptor.forClass(BizUserExpLog.class);
        verify(userExpLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getExpGained()).isEqualTo(350);
        assertThat(logCaptor.getValue().getRelatedId()).isEqualTo(88L);
    }

    @Test
    void shouldProvideLevelDetailsIconsTitlesAndPagedLogs() {
        BizUserExp userExp = userExp(2, 50, 250, 0);
        when(userExpRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(userExp));
        BizUserExpLog log = BizUserExpLog.builder()
                .id(1L)
                .actionType("ADD_ITEM")
                .actionDesc("添加牛奶")
                .expGained(3)
                .expBalance(100)
                .createdAt(BASE_TIME)
                .build();
        when(userExpLogRepository.findByUser_IdOrderByCreatedAtDesc(
                eq(USER_ID), any())).thenReturn(new PageImpl<>(List.of(log)));

        LevelInfoVO levelInfo = expService.getLevelInfo(USER_ID);
        LevelIconsVO icons = expService.calculateLevelIcons(85);
        var page = expService.getExpLogPage(USER_ID, PageRequest.of(0, 10));

        assertThat(levelInfo.getCurrentLevel()).isEqualTo(2);
        assertThat(levelInfo.getTitle()).isEqualTo("保鲜学徒");
        assertThat(levelInfo.getRequiredExp()).isEqualTo(200);
        assertThat(levelInfo.getProgressPercent()).isEqualTo(25.0);
        assertThat(levelInfo.getNextLevel().getLevel()).isEqualTo(3);
        assertThat(levelInfo.getNextLevel().getTitle()).isEqualTo("食材管家");
        assertThat(icons.getSnowman()).isEqualTo(1);
        assertThat(icons.getIceCream()).isEqualTo(1);
        assertThat(icons.getIce()).isEqualTo(1);
        assertThat(icons.getSnowflake()).isEqualTo(1);
        assertThat(expService.getLevelTitle(9)).isEqualTo("冰鲜之神 I");
        assertThat(page.getContent()).extracting(ExpLogVO::getCreatedAt)
                .containsExactly("2026-12-09 08:00:00");
    }

    private BizUserExp userExp(int level, int currentExp, int totalExp, int dailyExp) {
        BizUserExp userExp = BizUserExp.builder()
                .currentExp(currentExp)
                .totalExp(totalExp)
                .currentLevel(level)
                .dailyExpToday(dailyExp)
                .dailyExpDate(LocalDate.now(ZONE))
                .createdAt(BASE_TIME)
                .updatedAt(BASE_TIME)
                .build();
        userExp.setUserId(USER_ID);
        return userExp;
    }
}
