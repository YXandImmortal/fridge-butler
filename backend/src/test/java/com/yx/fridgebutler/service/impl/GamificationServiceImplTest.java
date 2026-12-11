package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.BizUserExp;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeCode;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AchievementSettingService;
import com.yx.fridgebutler.service.BadgeService;
import com.yx.fridgebutler.service.ExpService;
import com.yx.fridgebutler.service.FreshnessScoreService;
import com.yx.fridgebutler.service.MonthlyReportService;
import com.yx.fridgebutler.service.StreakService;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.vo.gamification.AchievementSettingsVO;
import com.yx.fridgebutler.vo.gamification.BadgeUnlockInfo;
import com.yx.fridgebutler.vo.gamification.BadgeVO;
import com.yx.fridgebutler.vo.gamification.FreshnessDimensionVO;
import com.yx.fridgebutler.vo.gamification.FreshnessScoreVO;
import com.yx.fridgebutler.vo.gamification.HeatmapDayVO;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import com.yx.fridgebutler.vo.gamification.MonthlyReportRewardVO;
import com.yx.fridgebutler.vo.gamification.MonthlyReportVO;
import com.yx.fridgebutler.vo.gamification.StreakInfoVO;
import com.yx.fridgebutler.vo.gamification.UserAchievementOverviewVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GamificationServiceImplTest {

    private static final Long USER_ID = 7L;

    @Mock
    private ExpService expService;

    @Mock
    private StreakService streakService;

    @Mock
    private AchievementSettingService achievementSettingService;

    @Mock
    private BadgeService badgeService;

    @Mock
    private FreshnessScoreService freshnessScoreService;

    @Mock
    private MonthlyReportService monthlyReportService;

    @Mock
    private SysUserRepository userRepository;

    @InjectMocks
    private GamificationServiceImpl gamificationService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("tester", null, List.of()));
        SysUser user = new SysUser();
        user.setId(USER_ID);
        when(userRepository.findByUsername("tester")).thenReturn(Optional.of(user));
        UserContextUtil userContextUtil = new UserContextUtil();
        ReflectionTestUtils.setField(userContextUtil, "userRepository", userRepository);
        userContextUtil.init();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldAggregateOverviewAndCalculateRewardsAndClampedDimensions() {
        BizUserExp before = userExp(1, 100, 20);
        BizUserExp after = userExp(2, 140, 60);
        when(expService.getOrCreateUserExp(USER_ID)).thenReturn(before, after);
        FreshnessScoreVO score = FreshnessScoreVO.builder()
                .score(96)
                .grade("S")
                .freshnessScore(100.4)
                .expiredControlScore(-2.4)
                .turnoverScore(49.6)
                .capacityScore(80.2)
                .build();
        when(freshnessScoreService.getTodayScore(USER_ID)).thenReturn(score);
        LevelInfoVO level = LevelInfoVO.builder().currentLevel(2).build();
        StreakInfoVO streak = mock(StreakInfoVO.class);
        AchievementSettingsVO settings = mock(AchievementSettingsVO.class);
        List<BadgeVO> badges = List.of(BadgeVO.builder().code(BadgeCode.FIRST_ITEM.getCode()).build());
        List<HeatmapDayVO> heatmap = List.of(mock(HeatmapDayVO.class));
        BadgeUnlockInfo unlocked = BadgeUnlockInfo.builder().code(BadgeCode.PERFECT_FRESHNESS.getCode()).build();
        when(expService.getLevelInfo(USER_ID)).thenReturn(level);
        when(streakService.getStreakInfo(USER_ID)).thenReturn(streak);
        when(achievementSettingService.getSettingVO(USER_ID)).thenReturn(settings);
        when(badgeService.getUserBadges(USER_ID)).thenReturn(badges);
        when(freshnessScoreService.getHeatmap(USER_ID, 365)).thenReturn(heatmap);
        when(badgeService.checkAndUnlockWithResult(USER_ID, BadgeTriggerType.FRESHNESS_SCORE, 96))
                .thenReturn(List.of(unlocked));
        when(expService.getDailyExpCap()).thenReturn(150);

        UserAchievementOverviewVO result = gamificationService.getOverview();

        assertThat(result.getLevel()).isSameAs(level);
        assertThat(result.getStreak()).isSameAs(streak);
        assertThat(result.getBadges()).isSameAs(badges);
        assertThat(result.getHeatmap()).isSameAs(heatmap);
        assertThat(result.getSettings()).isSameAs(settings);
        assertThat(result.getTodayExp()).isEqualTo(60);
        assertThat(result.getTodayExpLimit()).isEqualTo(150);
        assertThat(result.getFreshnessScore()).isEqualTo(96);
        assertThat(result.getScoreGrade()).isEqualTo("S");
        assertThat(result.getExpGained()).isEqualTo(40);
        assertThat(result.isLeveledUp()).isTrue();
        assertThat(result.getBadgesUnlocked()).containsExactly(unlocked);
        assertThat(result.getFreshnessDimensions())
                .extracting(FreshnessDimensionVO::getLabel, FreshnessDimensionVO::getScore)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("新鲜度", 100),
                        org.assertj.core.groups.Tuple.tuple("过期控制", 0),
                        org.assertj.core.groups.Tuple.tuple("周转效率", 50),
                        org.assertj.core.groups.Tuple.tuple("空间利用", 80));
    }

    @Test
    void shouldDelegateBadgeWallToCurrentUser() {
        List<BadgeVO> badges = List.of(BadgeVO.builder().code(BadgeCode.PROPHET.getCode()).build());
        when(badgeService.getUserBadges(USER_ID)).thenReturn(badges);

        assertThat(gamificationService.getUserBadges()).isSameAs(badges);
        verify(badgeService).getUserBadges(USER_ID);
    }

    @Test
    void shouldDelegateFreshnessScoreToCurrentUser() {
        FreshnessScoreVO score = FreshnessScoreVO.builder().score(88).grade("A").build();
        when(freshnessScoreService.getTodayScore(USER_ID)).thenReturn(score);

        assertThat(gamificationService.getFreshnessScore()).isSameAs(score);
        verify(freshnessScoreService).getTodayScore(USER_ID);
    }

    @Test
    void shouldPassRequestedHeatmapDays() {
        List<HeatmapDayVO> heatmap = List.of(mock(HeatmapDayVO.class));
        when(freshnessScoreService.getHeatmap(USER_ID, 30)).thenReturn(heatmap);

        assertThat(gamificationService.getHeatmap(30)).isSameAs(heatmap);
        verify(freshnessScoreService).getHeatmap(USER_ID, 30);
    }

    @Test
    void shouldQueryAndViewMonthlyReportForCurrentUser() {
        MonthlyReportVO report = mock(MonthlyReportVO.class);
        MonthlyReportRewardVO reward = mock(MonthlyReportRewardVO.class);
        when(monthlyReportService.getReport(USER_ID, "2026-11")).thenReturn(report);
        when(monthlyReportService.markAsViewed(USER_ID, "2026-11")).thenReturn(reward);

        assertThat(gamificationService.getMonthlyReport("2026-11")).isSameAs(report);
        assertThat(gamificationService.viewMonthlyReport("2026-11")).isSameAs(reward);
        verify(monthlyReportService).getReport(USER_ID, "2026-11");
        verify(monthlyReportService).markAsViewed(USER_ID, "2026-11");
    }

    private static BizUserExp userExp(int level, int totalExp, int dailyExp) {
        BizUserExp userExp = new BizUserExp();
        userExp.setCurrentLevel(level);
        userExp.setTotalExp(totalExp);
        userExp.setDailyExpToday(dailyExp);
        return userExp;
    }
}
