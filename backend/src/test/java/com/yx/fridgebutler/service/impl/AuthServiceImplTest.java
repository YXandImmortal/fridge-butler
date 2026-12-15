package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.auth.EmailCaptchaRequest;
import com.yx.fridgebutler.dto.auth.ForgotPasswordRequest;
import com.yx.fridgebutler.dto.auth.LoginRequest;
import com.yx.fridgebutler.dto.auth.RegisterRequest;
import com.yx.fridgebutler.dto.auth.ResetPasswordRequest;
import com.yx.fridgebutler.entity.SysConfig;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysConfigRepository;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AchievementSettingService;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.service.EmailService;
import com.yx.fridgebutler.service.ExpService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.service.StreakService;
import com.yx.fridgebutler.util.CaptchaManager;
import com.yx.fridgebutler.util.EmailCaptchaManager;
import com.yx.fridgebutler.util.IpRateLimiter;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private SysRoleRepository roleRepository;

    @Mock
    private SysConfigRepository sysConfigRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private CaptchaManager captchaManager;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private NotificationService notificationService;

    @Mock
    private EmailService emailService;

    @Mock
    private EmailCaptchaManager emailCaptchaManager;

    @Mock
    private IpRateLimiter ipRateLimiter;

    @Mock
    private ExpService expService;

    @Mock
    private StreakService streakService;

    @Mock
    private AchievementSettingService achievementSettingService;

    @Mock
    private AchievementSettlementService achievementSettlementService;

    @Mock
    private HttpServletRequest httpRequest;

    @InjectMocks
    private AuthServiceImpl authService;

    @Test
    void shouldLoginWithActivationRequirementAndLoginRewards() {
        LoginRequest request = new LoginRequest(" alice ", "password", "ABCD", "captcha-id", true);
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        SysUser user = user(USER_ID, "alice", false);
        user.setEmail(null);
        user.setIsActivated(false);
        when(userRepository.findByUsernameOrMobile("alice", "alice")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", user.getPassword())).thenReturn(true);
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role()));
        when(sysConfigRepository.findByConfigKey("sys.require_activation_key"))
                .thenReturn(Optional.of(SysConfig.builder().configValue("true").build()));
        when(jwtUtil.generateToken("alice", USER_ID, "USER", true, false)).thenReturn("jwt-token-longer");
        when(jwtUtil.getRememberMeExpiration()).thenReturn(1000L);
        when(achievementSettlementService.settle(
                USER_ID, ExpActionType.LOGIN, BadgeTriggerType.LOGIN, user))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(5).dailyExpToday(5).dailyExpLimit(150)
                        .level(LevelInfoVO.builder().currentLevel(1).build())
                        .badgesUnlocked(List.of()).build());
        long before = System.currentTimeMillis();

        LoginVO result = authService.login(request, httpRequest);
        long after = System.currentTimeMillis();

        assertThat(result.getToken()).isEqualTo("jwt-token-longer");
        assertThat(result.getNeedActivation()).isTrue();
        assertThat(result.getIsActivated()).isFalse();
        assertThat(result.getExpGained()).isEqualTo(5);
        assertThat(result.getRememberMe()).isTrue();
        assertThat(result.getExpireTime()).isBetween(before + 1000, after + 1000);
        assertThat(user.getLastLoginTime()).isNotNull();
        verify(userRepository).save(user);
        verify(notificationService).createBindEmailReminderIfAbsent(USER_ID);
    }

    @Test
    void shouldRejectLoginWithInvalidCaptchaBeforeUserLookup() {
        LoginRequest request = new LoginRequest("alice", "password", "WRONG", "bad-id", false);
        when(captchaManager.verifyCaptcha("bad-id", "WRONG")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginCaptchaError().getMessage());
        verifyNoInteractions(userRepository, jwtUtil, achievementSettlementService);
    }

    @Test
    void shouldRejectDisabledUserDuringLogin() {
        LoginRequest request = new LoginRequest("alice", "password", "ABCD", "captcha-id", false);
        SysUser user = user(USER_ID, "alice", true);
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.findByUsernameOrMobile("alice", "alice")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", user.getPassword())).thenReturn(true);

        assertThatThrownBy(() -> authService.login(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginForbidden().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
        verifyNoInteractions(jwtUtil, achievementSettlementService);
    }

    @Test
    void shouldRegisterUserAndInitializeGrowthAndNotifications() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "password", "password", " ", " ", null, "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role()));
        when(sysConfigRepository.findByConfigKey("sys.require_activation_key"))
                .thenReturn(Optional.of(SysConfig.builder().configValue("true").build()));
        when(passwordEncoder.encode("password")).thenReturn("encoded-password");
        when(userRepository.save(any(SysUser.class))).thenAnswer(invocation -> {
            SysUser saved = invocation.getArgument(0);
            saved.setId(USER_ID);
            return saved;
        });
        when(expService.getLevelInfo(USER_ID)).thenReturn(LevelInfoVO.builder().currentLevel(1).build());
        when(jwtUtil.generateToken("new-user", USER_ID, "USER", true, false)).thenReturn("register-token");
        when(jwtUtil.getRememberMeExpiration()).thenReturn(1000L);

        LoginVO result = authService.registerUser(request, httpRequest);

        assertThat(result.getToken()).isEqualTo("register-token");
        assertThat(result.getNeedActivation()).isTrue();
        assertThat(result.getIsActivated()).isFalse();
        assertThat(result.getExpGained()).isZero();
        assertThat(result.getDailyExpLimit()).isEqualTo(150);
        org.mockito.ArgumentCaptor<SysUser> captor = org.mockito.ArgumentCaptor.forClass(SysUser.class);
        verify(userRepository).save(captor.capture());
        SysUser saved = captor.getValue();
        assertThat(saved.getPassword()).isEqualTo("encoded-password");
        assertThat(saved.getMobile()).isNull();
        assertThat(saved.getEmail()).isNull();
        assertThat(saved.getAvatar()).isEqualTo("ice");
        assertThat(saved.getIsDeleted()).isFalse();
        assertThat(saved.getIsActivated()).isFalse();
        verify(expService).getOrCreateUserExp(USER_ID);
        verify(streakService).getOrCreateUserStreak(USER_ID);
        verify(achievementSettingService).getOrCreateSetting(USER_ID);
        verify(notificationService).initializeImportantNoticeForNewUser(USER_ID);
        verify(notificationService).createBindEmailReminderIfAbsent(USER_ID);
        verify(notificationService).createSystemNotification(
                eq(USER_ID), eq("欢迎来到冰箱管家！"), any(String.class), eq("VIEW_GUIDE"));
    }

    @Test
    void shouldRejectRegistrationWhenPasswordsDoNotMatch() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "one", "two", null, null, null, "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerPasswordNotMatch().getMessage());
        verify(userRepository, never()).existsByUsername("new-user");
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldSendRegistrationCaptchaWithNormalizedEmail() {
        EmailCaptchaRequest request = new EmailCaptchaRequest(" User@Example.com ", "REGISTER");
        when(ipRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(false);
        when(emailCaptchaManager.generateCaptcha("REGISTER", "user@example.com"))
                .thenReturn("123456");

        authService.sendEmailCaptcha(request, httpRequest);

        verify(emailService).sendTemplateMailSync(
                "user@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456");
    }

    @Test
    void shouldSendPasswordResetCaptchaForActiveBoundAccount() {
        ForgotPasswordRequest request = new ForgotPasswordRequest(" Reset@Example.com ");
        SysUser user = user(USER_ID, "alice", false);
        when(ipRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(userRepository.findByEmail("reset@example.com")).thenReturn(Optional.of(user));
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(emailCaptchaManager.generateCaptcha("RESET", "reset@example.com"))
                .thenReturn("654321");

        authService.sendPasswordResetCaptcha(request, httpRequest);

        verify(emailService).sendTemplateMail(
                "reset@example.com", EmailTemplate.PASSWORD_RESET, "654321");
    }

    @Test
    void shouldResetPasswordWithValidCaptchaAndNotification() {
        ResetPasswordRequest request = new ResetPasswordRequest(
                " Reset@Example.com ", "123456", "new-password", "new-password");
        SysUser user = user(USER_ID, "alice", false);
        when(userRepository.findByEmail("reset@example.com")).thenReturn(Optional.of(user));
        when(emailCaptchaManager.verifyCaptcha("RESET", "reset@example.com", "123456"))
                .thenReturn(true);
        when(passwordEncoder.matches("new-password", user.getPassword())).thenReturn(false);
        when(passwordEncoder.encode("new-password")).thenReturn("encoded-new-password");

        authService.resetPassword(request, httpRequest);

        assertThat(user.getPassword()).isEqualTo("encoded-new-password");
        assertThat(user.getPasswordUpdatedAt()).isNotNull();
        assertThat(user.getUpdateTime()).isNotNull();
        verify(userRepository).save(user);
        verify(notificationService).createSystemNotification(
                eq(USER_ID), eq("安全提醒：密码已重置"), any(String.class), eq("NONE"));
    }

    @Test
    void shouldRejectResetPasswordWhenNewPasswordMatchesOld() {
        ResetPasswordRequest request = new ResetPasswordRequest(
                "reset@example.com", "123456", "same-password", "same-password");
        SysUser user = user(USER_ID, "alice", false);
        when(userRepository.findByEmail("reset@example.com")).thenReturn(Optional.of(user));
        when(emailCaptchaManager.verifyCaptcha("RESET", "reset@example.com", "123456"))
                .thenReturn(true);
        when(passwordEncoder.matches("same-password", user.getPassword())).thenReturn(true);

        assertThatThrownBy(() -> authService.resetPassword(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.resetPasswordSameAsOld().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
        verifyNoInteractions(notificationService);
    }

    private SysUser user(Long id, String username, boolean deleted) {
        SysUser user = SysUser.builder()
                .id(id)
                .username(username)
                .password("encoded-password")
                .mobile("13800000000")
                .avatar("bot")
                .isDeleted(deleted)
                .isActivated(true)
                .guideCompleted(false)
                .createTime(BASE_TIME)
                .build();
        user.setRoleId(2L);
        return user;
    }

    private SysRole role() {
        return SysRole.builder().id(2L).roleCode("USER").roleName("普通用户").build();
    }
}
