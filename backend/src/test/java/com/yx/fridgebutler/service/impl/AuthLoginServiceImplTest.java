package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.service.UserAccountProvisioningService;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthLoginServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private NotificationService notificationService;

    @Mock
    private AchievementSettlementService achievementSettlementService;

    @Mock
    private UserAccountProvisioningService provisioningService;

    @InjectMocks
    private AuthLoginServiceImpl authLoginService;

    @Test
    void shouldCompleteWebLoginWithActivationRequirementAndLoginRewards() {
        SysUser user = user(USER_ID, "alice", false);
        user.setEmail(null);
        user.setPasswordUpdatedAt(null);
        SysRole role = role(2L, "USER", "普通用户");
        when(provisioningService.isActivationRequired()).thenReturn(true);
        when(jwtUtil.generateToken("alice", USER_ID, "USER", true, false)).thenReturn("jwt-token-longer");
        when(jwtUtil.getRememberMeExpiration()).thenReturn(1000L);
        AchievementSettlementResult settlement = AchievementSettlementResult.builder()
                .expGained(5)
                .dailyExpToday(5)
                .dailyExpLimit(150)
                .level(LevelInfoVO.builder().currentLevel(1).build())
                .badgesUnlocked(List.of())
                .leveledUp(true)
                .build();
        when(achievementSettlementService.settle(
                USER_ID, ExpActionType.LOGIN, BadgeTriggerType.LOGIN, user))
                .thenReturn(settlement);
        long before = System.currentTimeMillis();

        LoginVO result = authLoginService.completeLogin(user, role, true, false);
        long after = System.currentTimeMillis();

        assertThat(result.getToken()).isEqualTo("jwt-token-longer");
        assertThat(result.getNeedActivation()).isTrue();
        assertThat(result.getIsActivated()).isFalse();
        assertThat(result.getRequirePasswordChange()).isTrue();
        assertThat(result.getRememberMe()).isTrue();
        assertThat(result.getExpGained()).isEqualTo(5);
        assertThat(result.getDailyExpToday()).isEqualTo(5);
        assertThat(result.getDailyExpLimit()).isEqualTo(150);
        assertThat(result.getLeveledUp()).isTrue();
        assertThat(result.getBadgesUnlocked()).isEmpty();
        assertThat(result.getLevel()).isSameAs(settlement.getLevel());
        assertThat(result.getCreateTime()).isEqualTo("2026-12-09 08:00:00");
        assertThat(result.getExpireTime()).isBetween(before + 1000, after + 1000);
        assertThat(user.getLastLoginTime()).isNotNull();
        verify(userRepository).save(user);
        verify(notificationService).createBindEmailReminderIfAbsent(USER_ID);
    }

    @Test
    void shouldCompleteWechatLoginWithoutRequirePasswordChange() {
        SysUser user = user(USER_ID, "wx_user", true);
        user.setEmail("bound@example.com");
        user.setPasswordUpdatedAt(null);
        SysRole role = role(2L, "USER", "普通用户");
        when(provisioningService.isActivationRequired()).thenReturn(false);
        when(jwtUtil.generateToken("wx_user", USER_ID, "USER", true, true)).thenReturn("wechat-token");
        when(jwtUtil.getRememberMeExpiration()).thenReturn(2000L);
        when(achievementSettlementService.settle(
                USER_ID, ExpActionType.LOGIN, BadgeTriggerType.LOGIN, user))
                .thenReturn(settlement());

        LoginVO result = authLoginService.completeLogin(user, role, true, true);

        assertThat(result.getToken()).isEqualTo("wechat-token");
        assertThat(result.getRequirePasswordChange()).isFalse();
        assertThat(result.getNeedActivation()).isFalse();
        assertThat(result.getIsActivated()).isTrue();
        assertThat(result.getEmail()).isEqualTo("bound@example.com");
        verify(notificationService, never()).createBindEmailReminderIfAbsent(anyLong());
        verify(userRepository).save(user);
    }

    @Test
    void shouldCompleteAdminLoginWithoutRememberMeAndIgnoreActivationConfig() {
        SysUser user = user(USER_ID, "admin", true);
        user.setRoleId(1L);
        user.setIsActivated(null);
        user.setCreateTime(null);
        user.setEmail("   ");
        user.setPasswordUpdatedAt(BASE_TIME);
        SysRole role = role(1L, "ADMIN", "管理员");
        when(jwtUtil.generateToken("admin", USER_ID, "ADMIN", false, true)).thenReturn("admin-token");
        when(jwtUtil.getExpiration()).thenReturn(60_000L);
        when(achievementSettlementService.settle(
                USER_ID, ExpActionType.LOGIN, BadgeTriggerType.LOGIN, user))
                .thenReturn(settlement());
        long before = System.currentTimeMillis();

        LoginVO result = authLoginService.completeLogin(user, role, false, false);
        long after = System.currentTimeMillis();

        assertThat(result.getToken()).isEqualTo("admin-token");
        assertThat(result.getRememberMe()).isFalse();
        assertThat(result.getNeedActivation()).isFalse();
        assertThat(result.getIsActivated()).isNull();
        assertThat(result.getCreateTime()).isNull();
        assertThat(result.getRequirePasswordChange()).isFalse();
        assertThat(result.getExpireTime()).isBetween(before + 60_000L, after + 60_000L);
        verify(provisioningService, never()).isActivationRequired();
        verify(notificationService).createBindEmailReminderIfAbsent(USER_ID);
    }

    @Test
    void shouldBuildRegisterResponseWithInitialLevelAndZeroRewards() {
        SysUser user = user(USER_ID, "new-user", false);
        user.setMobile(null);
        user.setEmail(null);
        SysRole role = role(2L, "USER", "普通用户");
        LevelInfoVO level = LevelInfoVO.builder().currentLevel(1).build();
        when(provisioningService.isActivationRequired()).thenReturn(true);
        when(jwtUtil.generateToken("new-user", USER_ID, "USER", true, false)).thenReturn("register-token");
        when(jwtUtil.getRememberMeExpiration()).thenReturn(5000L);
        long before = System.currentTimeMillis();

        LoginVO result = authLoginService.buildRegisterResponse(user, role, level);
        long after = System.currentTimeMillis();

        assertThat(result.getToken()).isEqualTo("register-token");
        assertThat(result.getRememberMe()).isTrue();
        assertThat(result.getNeedActivation()).isTrue();
        assertThat(result.getIsActivated()).isFalse();
        assertThat(result.getRequirePasswordChange()).isNull();
        assertThat(result.getExpGained()).isZero();
        assertThat(result.getDailyExpToday()).isZero();
        assertThat(result.getDailyExpLimit()).isEqualTo(150);
        assertThat(result.getBadgesUnlocked()).isEmpty();
        assertThat(result.getLeveledUp()).isFalse();
        assertThat(result.getLevel()).isSameAs(level);
        assertThat(result.getExpireTime()).isBetween(before + 5000L, after + 5000L);
        verifyNoInteractions(userRepository, achievementSettlementService, notificationService);
    }

    @Test
    void shouldBuildActivationResponseWithRoleAndPasswordRequirement() {
        SysUser user = user(USER_ID, "alice", true);
        user.setPasswordUpdatedAt(null);
        SysRole role = role(2L, "USER", "普通用户");
        when(jwtUtil.generateToken("alice", USER_ID, "USER", true, true)).thenReturn("activated-token");
        when(jwtUtil.getRememberMeExpiration()).thenReturn(1000L);
        long before = System.currentTimeMillis();

        LoginVO result = authLoginService.buildActivationResponse(user, role);
        long after = System.currentTimeMillis();

        assertThat(result.getToken()).isEqualTo("activated-token");
        assertThat(result.getRoleName()).isEqualTo("普通用户");
        assertThat(result.getRememberMe()).isTrue();
        assertThat(result.getIsActivated()).isTrue();
        assertThat(result.getNeedActivation()).isFalse();
        assertThat(result.getRequirePasswordChange()).isTrue();
        assertThat(result.getEmail()).isNull();
        assertThat(result.getExpireTime()).isBetween(before + 1000L, after + 1000L);
        verifyNoInteractions(userRepository, achievementSettlementService,
                notificationService, provisioningService);
    }

    @Test
    void shouldBuildActivationResponseWithFallbackRoleWhenRoleNull() {
        SysUser user = user(USER_ID, "alice", true);
        user.setPasswordUpdatedAt(BASE_TIME);
        when(jwtUtil.generateToken("alice", USER_ID, "USER", true, true)).thenReturn("activated-token");
        when(jwtUtil.getRememberMeExpiration()).thenReturn(1000L);

        LoginVO result = authLoginService.buildActivationResponse(user, null);

        assertThat(result.getRoleName()).isEqualTo("USER");
        assertThat(result.getRequirePasswordChange()).isFalse();
        assertThat(result.getIsActivated()).isTrue();
    }

    private AchievementSettlementResult settlement() {
        return AchievementSettlementResult.builder()
                .expGained(5)
                .dailyExpToday(5)
                .dailyExpLimit(150)
                .level(LevelInfoVO.builder().currentLevel(1).build())
                .badgesUnlocked(List.of())
                .build();
    }

    private SysUser user(Long id, String username, boolean activated) {
        SysUser user = SysUser.builder()
                .id(id)
                .username(username)
                .password("encoded-password")
                .mobile("13800000000")
                .avatar("bot")
                .isDeleted(false)
                .isActivated(activated)
                .guideCompleted(false)
                .createTime(BASE_TIME)
                .build();
        user.setRoleId(2L);
        return user;
    }

    private SysRole role(Long id, String roleCode, String roleName) {
        return SysRole.builder().id(id).roleCode(roleCode).roleName(roleName).build();
    }
}
