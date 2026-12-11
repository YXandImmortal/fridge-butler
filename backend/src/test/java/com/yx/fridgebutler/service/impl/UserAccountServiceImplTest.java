package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.user.UserChangePasswordRequest;
import com.yx.fridgebutler.dto.user.UserEmailCaptchaRequest;
import com.yx.fridgebutler.dto.user.UserInitPasswordRequest;
import com.yx.fridgebutler.dto.user.UserUpdateAvatarRequest;
import com.yx.fridgebutler.dto.user.UserUpdateRequest;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.service.EmailService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.util.CaptchaManager;
import com.yx.fridgebutler.util.EmailCaptchaManager;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.ExpActionResultVO;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import com.yx.fridgebutler.vo.user.UserInfoVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAccountServiceImplTest {

    private static final Long USER_ID = 7L;

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private SysRoleRepository roleRepository;

    @Mock
    private CaptchaManager captchaManager;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmailCaptchaManager emailCaptchaManager;

    @Mock
    private EmailService emailService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private AchievementSettlementService achievementSettlementService;

    @InjectMocks
    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldAssembleUserInfoWithRoleAndShanghaiCreateTime() {
        SysUser user = currentUser();
        user.setRoleId(2L);
        user.setAvatar("avatar-1");
        user.setMobile("13800000000");
        user.setEmail("alice@example.com");
        user.setGuideCompleted(true);
        user.setIsActivated(true);
        user.setCreateTime(Instant.parse("2026-12-01T00:00:00Z"));
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(
                SysRole.builder().id(2L).roleName("普通用户").build()));

        UserInfoVO result = userService.getUserInfo();

        assertThat(result.getUsername()).isEqualTo("alice");
        assertThat(result.getRoleName()).isEqualTo("普通用户");
        assertThat(result.getCreateTime()).isEqualTo("2026-12-01 08:00:00");
        assertThat(result.getGuideCompleted()).isTrue();
        assertThat(result.getIsActivated()).isTrue();
        assertThat(result.getEmail()).isEqualTo("alice@example.com");
    }

    @Test
    void shouldNormalizeBlankMobileWhenUpdatingProfile() {
        SysUser user = currentUser();
        user.setMobile("13800000000");
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));

        userService.updateUser(new UserUpdateRequest("alice", "   "));

        assertThat(user.getUsername()).isEqualTo("alice");
        assertThat(user.getMobile()).isNull();
        verify(userRepository).save(user);
    }

    @Test
    void shouldRejectUsernameOccupiedByAnotherUser() {
        SysUser user = currentUser();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(
                SysUser.builder().id(99L).username("bob").build()));

        assertThatThrownBy(() -> userService.updateUser(new UserUpdateRequest("bob", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.updateUserUsernameExist().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldChangePasswordAndCreateSecurityNotification() {
        SysUser user = currentUser();
        user.setPassword("encoded-old");
        when(captchaManager.verifyCaptcha("captcha-id", "1234")).thenReturn(true);
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("old-password", "encoded-old")).thenReturn(true);
        when(passwordEncoder.encode("new-password")).thenReturn("encoded-new");
        UserChangePasswordRequest request = new UserChangePasswordRequest(
                "old-password", "new-password", "new-password", "1234", "captcha-id");

        userService.changePassword(request);

        assertThat(user.getPassword()).isEqualTo("encoded-new");
        assertThat(user.getPasswordUpdatedAt()).isNotNull();
        verify(userRepository).save(user);
        verify(notificationService).createSystemNotification(
                eq(USER_ID), eq("安全提醒：密码已修改"), any(), eq("NONE"));
    }

    @Test
    void shouldRejectPasswordChangeWhenCaptchaIsInvalid() {
        when(captchaManager.verifyCaptcha("captcha-id", "bad")).thenReturn(false);
        UserChangePasswordRequest request = new UserChangePasswordRequest(
                "old-password", "new-password", "new-password", "bad", "captcha-id");

        assertThatThrownBy(() -> userService.changePassword(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginCaptchaError().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
        verifyNoInteractions(notificationService);
    }

    @Test
    void shouldUpdateAvatar() {
        SysUser user = currentUser();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));

        userService.updateAvatar(new UserUpdateAvatarRequest("avatar-2"));

        assertThat(user.getAvatar()).isEqualTo("avatar-2");
        verify(userRepository).save(user);
    }

    @Test
    void shouldCompleteGuideAndReturnAchievementSettlement() {
        SysUser user = currentUser();
        user.setGuideCompleted(false);
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        LevelInfoVO level = LevelInfoVO.builder().currentLevel(2).build();
        when(achievementSettlementService.settle(
                USER_ID, ExpActionType.GUIDE, BadgeTriggerType.COMPLETE_GUIDE, null))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(30)
                        .dailyExpToday(80)
                        .dailyExpLimit(150)
                        .leveledUp(true)
                        .currentLevel(2)
                        .level(level)
                        .badgesUnlocked(List.of())
                        .build());

        ExpActionResultVO result = userService.completeGuide();

        assertThat(user.getGuideCompleted()).isTrue();
        verify(userRepository).save(user);
        assertThat(result.getExpGained()).isEqualTo(30);
        assertThat(result.getDailyExpToday()).isEqualTo(80);
        assertThat(result.isLeveledUp()).isTrue();
        assertThat(result.getLevel()).isSameAs(level);
    }

    @Test
    void shouldInitializePasswordOnlyForUserWithoutPreviousPasswordUpdate() {
        SysUser user = currentUser();
        user.setPasswordUpdatedAt(null);
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("new-password")).thenReturn("encoded-new");

        userService.initPassword(new UserInitPasswordRequest("new-password", "new-password"));

        assertThat(user.getPassword()).isEqualTo("encoded-new");
        assertThat(user.getPasswordUpdatedAt()).isNotNull();
        verify(userRepository).save(user);
    }

    @Test
    void shouldRejectPasswordInitializationWhenPasswordWasAlreadyChanged() {
        SysUser user = currentUser();
        user.setPasswordUpdatedAt(Instant.parse("2026-12-01T00:00:00Z"));
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.initPassword(
                new UserInitPasswordRequest("new-password", "new-password")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.initPasswordNotAllowed().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldSendNormalizedBindEmailCaptcha() {
        SysUser user = currentUser();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(userRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(emailCaptchaManager.generateCaptcha("BIND", "new@example.com")).thenReturn("123456");

        userService.sendBindEmailCaptcha(new UserEmailCaptchaRequest(" New@Example.com "));

        verify(emailService).sendTemplateMailSync(
                "new@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456");
    }

    private static SysUser currentUser() {
        return SysUser.builder().id(USER_ID).username("alice").build();
    }
}
