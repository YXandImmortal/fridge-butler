package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.auth.EmailCaptchaRequest;
import com.yx.fridgebutler.dto.auth.LoginRequest;
import com.yx.fridgebutler.dto.auth.RegisterRequest;
import com.yx.fridgebutler.dto.auth.ResetPasswordRequest;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AuthLoginService;
import com.yx.fridgebutler.service.EmailService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.service.UserAccountProvisioningService;
import com.yx.fridgebutler.util.CaptchaManager;
import com.yx.fridgebutler.util.EmailCaptchaManager;
import com.yx.fridgebutler.util.IpRateLimiter;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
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
    private PasswordEncoder passwordEncoder;

    @Mock
    private CaptchaManager captchaManager;

    @Mock
    private NotificationService notificationService;

    @Mock
    private EmailService emailService;

    @Mock
    private EmailCaptchaManager emailCaptchaManager;

    @Mock
    private IpRateLimiter ipRateLimiter;

    @Mock
    private UserAccountProvisioningService provisioningService;

    @Mock
    private AuthLoginService authLoginService;

    @Mock
    private HttpServletRequest httpRequest;

    @InjectMocks
    private AuthServiceImpl authService;

    @Test
    void shouldDelegateLoginToAuthLoginServiceWithRememberMeAndRole() {
        LoginRequest request = new LoginRequest(" alice ", "password", "ABCD", "captcha-id", true);
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        SysUser user = user(USER_ID, "alice", false);
        SysRole role = role();
        when(userRepository.findByUsernameOrMobile("alice", "alice")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", user.getPassword())).thenReturn(true);
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role));
        LoginVO expected = LoginVO.builder()
                .token("jwt-token-longer")
                .userId(USER_ID)
                .needActivation(true)
                .rememberMe(true)
                .build();
        when(authLoginService.completeLogin(user, role, true, false)).thenReturn(expected);

        LoginVO result = authService.login(request, httpRequest);

        assertThat(result).isSameAs(expected);
        verify(authLoginService).completeLogin(user, role, true, false);
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldRejectLoginWithInvalidCaptchaBeforeUserLookup() {
        LoginRequest request = new LoginRequest("alice", "password", "WRONG", "bad-id", false);
        when(captchaManager.verifyCaptcha("bad-id", "WRONG")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginCaptchaError().getMessage());
        verifyNoInteractions(userRepository, authLoginService);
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
        verifyNoInteractions(authLoginService);
    }

    @Test
    void shouldDelegateRegistrationToProvisioningAndLoginResponse() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "password", "password", " ", " ", null, "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);
        SysRole role = role();
        SysUser newUser = user(USER_ID, "new-user", false);
        newUser.setMobile(null);
        newUser.setEmail(null);
        newUser.setIsActivated(false);
        LevelInfoVO level = LevelInfoVO.builder().currentLevel(1).build();
        UserAccountProvisioningService.ProvisionedUser provisioned =
                new UserAccountProvisioningService.ProvisionedUser(newUser, role, level);
        when(provisioningService.createWebUser("new-user", "password", null, null))
                .thenReturn(provisioned);
        LoginVO expected = LoginVO.builder()
                .token("register-token")
                .needActivation(true)
                .isActivated(false)
                .expGained(0)
                .dailyExpLimit(150)
                .level(level)
                .build();
        when(authLoginService.buildRegisterResponse(newUser, role, level)).thenReturn(expected);

        LoginVO result = authService.registerUser(request, httpRequest);

        assertThat(result).isSameAs(expected);
        verify(provisioningService).createWebUser("new-user", "password", null, null);
        verify(authLoginService).buildRegisterResponse(newUser, role, level);
        verify(userRepository, never()).save(any(SysUser.class));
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
        verifyNoInteractions(provisioningService, authLoginService);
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
                "user@example.com", EmailTemplate.REGISTER_CAPTCHA, "123456");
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
