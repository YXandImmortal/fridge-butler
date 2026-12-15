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
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * AuthServiceImpl 分支补充测试。
 * <p>聚焦权限、校验、异常与安全相关路径，不重复现有 AuthServiceImplTest 已覆盖的正常主流程。</p>
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceImplBranchTest {

    private static final Long USER_ID = 7L;
    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");
    private static final String ACTIVATION_KEY = "sys.require_activation_key";
    private static final String TOKEN = "login-token-123456";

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

    // ======================== login ========================

    @Test
    void shouldRejectLoginWhenCaptchaIdMissingBeforeQueryingCaptchaOrUser() {
        LoginRequest request = new LoginRequest("alice", "password", "ABCD", null, false);

        assertThatThrownBy(() -> authService.login(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginCaptchaError().getMessage());
        verifyNoInteractions(captchaManager, userRepository, jwtUtil);
    }

    @Test
    void shouldRejectLoginWithWrongPassword() {
        LoginRequest request = new LoginRequest("alice", "wrong-password", "ABCD", "captcha-id", false);
        SysUser user = baseUser(USER_ID, "alice");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.findByUsernameOrMobile("alice", "alice")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", user.getPassword())).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginAuthFailed().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
        verifyNoInteractions(roleRepository, jwtUtil, achievementSettlementService);
    }

    @Test
    void shouldRejectLoginWhenUserRoleNotFound() {
        LoginRequest request = new LoginRequest("alice", "password", "ABCD", "captcha-id", false);
        SysUser user = baseUser(USER_ID, "alice");
        user.setRoleId(99L);
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.findByUsernameOrMobile("alice", "alice")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", user.getPassword())).thenReturn(true);
        when(roleRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginRoleNotFound().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
        verifyNoInteractions(jwtUtil, achievementSettlementService);
    }

    @Test
    void shouldLoginAdminWithoutActivationCheckAndHandleNullAccountCreateTimeAndBlankEmail() {
        // 账号为 null 时按空字符串查询；非普通角色跳过激活配置校验；空邮箱触发绑定提醒
        LoginRequest request = new LoginRequest(null, "password", "ABCD", "captcha-id", false);
        SysUser user = baseUser(USER_ID, "admin");
        user.setRoleId(1L);
        user.setIsDeleted(null);
        user.setCreateTime(null);
        user.setEmail("   ");
        user.setPasswordUpdatedAt(BASE_TIME);
        SysRole adminRole = SysRole.builder().id(1L).roleCode("ADMIN").roleName("管理员").build();
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.findByUsernameOrMobile("", "")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", user.getPassword())).thenReturn(true);
        when(roleRepository.findById(1L)).thenReturn(Optional.of(adminRole));
        when(jwtUtil.generateToken("admin", USER_ID, "ADMIN", false, true)).thenReturn(TOKEN);
        when(jwtUtil.getExpiration()).thenReturn(60000L);
        when(achievementSettlementService.settle(
                eq(USER_ID), eq(ExpActionType.LOGIN), eq(BadgeTriggerType.LOGIN), eq(user)))
                .thenReturn(settlement());
        long before = System.currentTimeMillis();

        LoginVO result = authService.login(request, httpRequest);
        long after = System.currentTimeMillis();

        assertThat(result.getToken()).isEqualTo(TOKEN);
        assertThat(result.getNeedActivation()).isFalse();
        assertThat(result.getIsActivated()).isTrue();
        assertThat(result.getRememberMe()).isFalse();
        assertThat(result.getCreateTime()).isNull();
        assertThat(result.getRequirePasswordChange()).isFalse();
        assertThat(result.getExpireTime()).isBetween(before + 60000L, after + 60000L);
        verify(userRepository).save(user);
        verify(notificationService).createBindEmailReminderIfAbsent(USER_ID);
        verifyNoInteractions(sysConfigRepository);
    }

    @Test
    void shouldLoginNormalUserWhenActivationDisabledAndHandleNullFlagsAndBoundEmail() {
        // 激活开关关闭时普通用户无需激活；isActivated/isDeleted 为 null 按未激活/未禁用处理
        LoginRequest request = new LoginRequest(" bob ", "password", "ABCD", "captcha-id", null);
        SysUser user = baseUser(USER_ID, "bob");
        user.setIsActivated(null);
        user.setIsDeleted(null);
        user.setPasswordUpdatedAt(null);
        user.setEmail("bob@example.com");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.findByUsernameOrMobile("bob", "bob")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", user.getPassword())).thenReturn(true);
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role()));
        when(sysConfigRepository.findByConfigKey(ACTIVATION_KEY)).thenReturn(Optional.empty());
        when(jwtUtil.generateToken("bob", USER_ID, "USER", false, true)).thenReturn(TOKEN);
        when(jwtUtil.getExpiration()).thenReturn(30000L);
        when(achievementSettlementService.settle(
                eq(USER_ID), eq(ExpActionType.LOGIN), eq(BadgeTriggerType.LOGIN), eq(user)))
                .thenReturn(settlement());
        long before = System.currentTimeMillis();

        LoginVO result = authService.login(request, httpRequest);
        long after = System.currentTimeMillis();

        assertThat(result.getToken()).isEqualTo(TOKEN);
        assertThat(result.getNeedActivation()).isFalse();
        assertThat(result.getIsActivated()).isNull();
        assertThat(result.getRememberMe()).isFalse();
        assertThat(result.getRequirePasswordChange()).isTrue();
        assertThat(result.getEmail()).isEqualTo("bob@example.com");
        assertThat(result.getCreateTime()).isNotNull();
        assertThat(result.getExpireTime()).isBetween(before + 30000L, after + 30000L);
        verify(notificationService, never()).createBindEmailReminderIfAbsent(anyLong());
    }

    // ======================== registerUser ========================

    @Test
    void shouldRejectRegisterWhenCaptchaIdMissingBeforeQueryingCaptchaOrRepository() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", null, null, null, "ABCD", null);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginCaptchaError().getMessage());
        verifyNoInteractions(captchaManager, userRepository);
    }

    @Test
    void shouldRejectRegisterWhenCaptchaWrong() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", null, null, null, "WRONG", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "WRONG")).thenReturn(false);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginCaptchaError().getMessage());
        verifyNoInteractions(userRepository);
    }

    @Test
    void shouldRejectRegisterWhenUsernameAlreadyExists() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", null, null, null, "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(true);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerUserExist().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldRejectRegisterWhenMobileFormatInvalid() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", "12345", null, null, "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerPhoneFormatError().getMessage());
        verify(userRepository, never()).existsByMobile(any());
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldRejectRegisterWhenMobileAlreadyExists() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", "13800000000", null, null, "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);
        when(userRepository.existsByMobile("13800000000")).thenReturn(true);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerPhoneExist().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldRejectRegisterWhenEmailAlreadyBoundAfterNormalizing() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", null, " User@Example.com ", "123456", "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailAlreadyBound().getMessage());
        verifyNoInteractions(emailCaptchaManager);
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldRejectRegisterWhenEmailProvidedWithoutEmailCaptcha() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", null, "user@example.com", null, "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(false);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailCaptchaError().getMessage());
        verifyNoInteractions(emailCaptchaManager);
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldRejectRegisterWhenEmailCaptchaBlank() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", null, "user@example.com", "   ", "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(false);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailCaptchaError().getMessage());
        verifyNoInteractions(emailCaptchaManager);
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldRejectRegisterWhenEmailCaptchaWrongOrExpired() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", null, "user@example.com", "123456", "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(false);
        when(emailCaptchaManager.verifyCaptcha("REGISTER", "user@example.com", "123456"))
                .thenReturn(false);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailCaptchaError().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldRejectRegisterWhenEmailCaptchaProvidedButEmailBlank() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", null, "   ", "123456", "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailCaptchaError().getMessage());
        verifyNoInteractions(emailCaptchaManager);
        verify(userRepository, never()).existsByEmail(any());
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldRejectRegisterWhenDefaultRoleNotFound() {
        RegisterRequest request = new RegisterRequest(
                "new-user", "pw", "pw", null, null, null, "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);
        when(roleRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.registerUser(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerUserRoleNotFound().getMessage());
        verifyNoInteractions(passwordEncoder, jwtUtil);
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldRegisterWithEmailAndActivatedWhenActivationDisabled() {
        RegisterRequest request = new RegisterRequest(
                "mail-user", "pw", "pw", "13800000000",
                " User@Example.com ", "123456", "ABCD", "captcha-id");
        when(captchaManager.verifyCaptcha("captcha-id", "ABCD")).thenReturn(true);
        when(userRepository.existsByUsername("mail-user")).thenReturn(false);
        when(userRepository.existsByMobile("13800000000")).thenReturn(false);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(false);
        when(emailCaptchaManager.verifyCaptcha("REGISTER", "user@example.com", "123456"))
                .thenReturn(true);
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role()));
        when(sysConfigRepository.findByConfigKey(ACTIVATION_KEY))
                .thenReturn(Optional.of(SysConfig.builder().configValue("false").build()));
        when(passwordEncoder.encode("pw")).thenReturn("encoded-pw");
        when(userRepository.save(any(SysUser.class))).thenAnswer(invocation -> {
            SysUser saved = invocation.getArgument(0);
            saved.setId(USER_ID);
            return saved;
        });
        when(expService.getLevelInfo(USER_ID))
                .thenReturn(LevelInfoVO.builder().currentLevel(1).build());
        when(jwtUtil.generateToken("mail-user", USER_ID, "USER", true, true)).thenReturn(TOKEN);
        when(jwtUtil.getRememberMeExpiration()).thenReturn(120000L);
        long before = System.currentTimeMillis();

        LoginVO result = authService.registerUser(request, httpRequest);
        long after = System.currentTimeMillis();

        assertThat(result.getToken()).isEqualTo(TOKEN);
        assertThat(result.getNeedActivation()).isFalse();
        assertThat(result.getIsActivated()).isTrue();
        assertThat(result.getRememberMe()).isTrue();
        assertThat(result.getEmail()).isEqualTo("user@example.com");
        assertThat(result.getMobile()).isEqualTo("13800000000");
        assertThat(result.getExpireTime()).isBetween(before + 120000L, after + 120000L);
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userRepository).save(captor.capture());
        SysUser saved = captor.getValue();
        assertThat(saved.getUsername()).isEqualTo("mail-user");
        assertThat(saved.getEmail()).isEqualTo("user@example.com");
        assertThat(saved.getMobile()).isEqualTo("13800000000");
        assertThat(saved.getIsActivated()).isTrue();
        assertThat(saved.getIsDeleted()).isFalse();
        assertThat(saved.getPassword()).isEqualTo("encoded-pw");
        verify(notificationService, never()).createBindEmailReminderIfAbsent(anyLong());
        verify(notificationService).initializeImportantNoticeForNewUser(USER_ID);
    }

    // ======================== sendEmailCaptcha ========================

    @Test
    void shouldRejectSendEmailCaptchaWhenEmailServiceDisabled() {
        EmailCaptchaRequest request = new EmailCaptchaRequest("user@example.com", "REGISTER");
        when(emailService.isEmailEnabled()).thenReturn(false);

        assertThatThrownBy(() -> authService.sendEmailCaptcha(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailSendFailed().getMessage());
        verifyNoInteractions(userRepository, emailCaptchaManager);
        verify(emailService, never()).sendTemplateMailSync(any(), any(), any());
    }

    @Test
    void shouldRejectRegisterEmailCaptchaWhenEmailAlreadyBound() {
        EmailCaptchaRequest request = new EmailCaptchaRequest("user@example.com", "REGISTER");
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.sendEmailCaptcha(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailAlreadyBound().getMessage());
        verifyNoInteractions(emailCaptchaManager);
        verify(emailService, never()).sendTemplateMailSync(any(), any(), any());
    }

    @Test
    void shouldRejectResetEmailCaptchaWhenEmailNotBound() {
        EmailCaptchaRequest request = new EmailCaptchaRequest("missing@example.com", "RESET");
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.sendEmailCaptcha(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailNotBound().getMessage());
        verifyNoInteractions(emailCaptchaManager);
    }

    @Test
    void shouldRejectResetEmailCaptchaWhenBoundAccountDisabled() {
        EmailCaptchaRequest request = new EmailCaptchaRequest("user@example.com", "RESET");
        SysUser user = baseUser(USER_ID, "alice");
        user.setIsDeleted(true);
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.sendEmailCaptcha(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.userNotFound().getMessage());
        verifyNoInteractions(emailCaptchaManager);
    }

    @Test
    void shouldSendResetEmailCaptchaThroughGenericEndpointUsingVerificationTemplate() {
        // 记录当前实现行为：通用接口 type=RESET 仍使用 EMAIL_VERIFICATION 模板（疑似缺陷，仅固化现状）
        EmailCaptchaRequest request = new EmailCaptchaRequest(" User@Example.com ", "RESET");
        SysUser user = baseUser(USER_ID, "alice");
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(emailCaptchaManager.generateCaptcha("RESET", "user@example.com")).thenReturn("222222");

        authService.sendEmailCaptcha(request, httpRequest);

        verify(emailService).sendTemplateMailSync(
                "user@example.com", EmailTemplate.EMAIL_VERIFICATION, "222222");
    }

    @Test
    void shouldSendEmailCaptchaForOtherTypeWithoutPrecheck() {
        EmailCaptchaRequest request = new EmailCaptchaRequest(" user@example.com ", "BIND");
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(emailCaptchaManager.generateCaptcha("BIND", "user@example.com")).thenReturn("111111");

        authService.sendEmailCaptcha(request, httpRequest);

        verify(emailService).sendTemplateMailSync(
                "user@example.com", EmailTemplate.EMAIL_VERIFICATION, "111111");
        verifyNoInteractions(userRepository);
    }

    @Test
    void shouldRejectSendEmailCaptchaWhenTooFrequent() {
        EmailCaptchaRequest request = new EmailCaptchaRequest("user@example.com", "REGISTER");
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(false);
        when(emailCaptchaManager.generateCaptcha("REGISTER", "user@example.com"))
                .thenThrow(new IllegalStateException("发送过于频繁"));

        assertThatThrownBy(() -> authService.sendEmailCaptcha(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailSendTooFrequent().getMessage());
        verify(emailService, never()).sendTemplateMailSync(any(), any(), any());
    }

    @Test
    void shouldNormalizeNullEmailToEmptyStringInSendEmailCaptcha() {
        EmailCaptchaRequest request = new EmailCaptchaRequest(null, "REGISTER");
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(userRepository.existsByEmail("")).thenReturn(false);
        when(emailCaptchaManager.generateCaptcha("REGISTER", "")).thenReturn("333333");

        authService.sendEmailCaptcha(request, httpRequest);

        verify(emailService).sendTemplateMailSync("", EmailTemplate.EMAIL_VERIFICATION, "333333");
    }

    // ======================== sendPasswordResetCaptcha ========================

    @Test
    void shouldRejectForgotPasswordWhenEmailNotBound() {
        ForgotPasswordRequest request = new ForgotPasswordRequest(" Reset@Example.com ");
        when(userRepository.findByEmail("reset@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.sendPasswordResetCaptcha(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailNotBound().getMessage());
        verifyNoInteractions(emailService, emailCaptchaManager);
    }

    @Test
    void shouldRejectForgotPasswordWhenBoundAccountDisabled() {
        ForgotPasswordRequest request = new ForgotPasswordRequest("reset@example.com");
        SysUser user = baseUser(USER_ID, "alice");
        user.setIsDeleted(true);
        when(userRepository.findByEmail("reset@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.sendPasswordResetCaptcha(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.userNotFound().getMessage());
        verifyNoInteractions(emailService, emailCaptchaManager);
    }

    @Test
    void shouldRejectForgotPasswordWhenEmailServiceDisabled() {
        ForgotPasswordRequest request = new ForgotPasswordRequest("reset@example.com");
        SysUser user = baseUser(USER_ID, "alice");
        when(userRepository.findByEmail("reset@example.com")).thenReturn(Optional.of(user));
        when(emailService.isEmailEnabled()).thenReturn(false);

        assertThatThrownBy(() -> authService.sendPasswordResetCaptcha(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailSendFailed().getMessage());
        verifyNoInteractions(emailCaptchaManager);
        verify(emailService, never()).sendTemplateMailSync(any(), any(), any());
    }

    @Test
    void shouldRejectForgotPasswordWhenTooFrequent() {
        ForgotPasswordRequest request = new ForgotPasswordRequest("reset@example.com");
        SysUser user = baseUser(USER_ID, "alice");
        when(userRepository.findByEmail("reset@example.com")).thenReturn(Optional.of(user));
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(emailCaptchaManager.generateCaptcha("RESET", "reset@example.com"))
                .thenThrow(new IllegalStateException("发送过于频繁"));

        assertThatThrownBy(() -> authService.sendPasswordResetCaptcha(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailSendTooFrequent().getMessage());
        verify(emailService, never()).sendTemplateMailSync(any(), any(), any());
    }

    // ======================== resetPassword ========================

    @Test
    void shouldRejectResetPasswordWhenEmailNotBound() {
        ResetPasswordRequest request = new ResetPasswordRequest(
                "missing@example.com", "123456", "new-password", "new-password");
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.resetPassword(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailNotBound().getMessage());
        verifyNoInteractions(emailCaptchaManager, passwordEncoder, notificationService);
    }

    @Test
    void shouldRejectResetPasswordWhenEmailIsNullAndNormalizedToEmpty() {
        ResetPasswordRequest request = new ResetPasswordRequest(
                null, "123456", "new-password", "new-password");
        when(userRepository.findByEmail("")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.resetPassword(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailNotBound().getMessage());
        verifyNoInteractions(emailCaptchaManager, passwordEncoder);
    }

    @Test
    void shouldRejectResetPasswordWhenBoundAccountDisabled() {
        ResetPasswordRequest request = new ResetPasswordRequest(
                "reset@example.com", "123456", "new-password", "new-password");
        SysUser user = baseUser(USER_ID, "alice");
        user.setIsDeleted(true);
        when(userRepository.findByEmail("reset@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.resetPassword(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.userNotFound().getMessage());
        verifyNoInteractions(emailCaptchaManager, passwordEncoder, notificationService);
    }

    @Test
    void shouldRejectResetPasswordWhenNewPasswordsDoNotMatch() {
        ResetPasswordRequest request = new ResetPasswordRequest(
                "reset@example.com", "123456", "new-password", "different-password");
        SysUser user = baseUser(USER_ID, "alice");
        when(userRepository.findByEmail("reset@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.resetPassword(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.changePasswordNotMatch().getMessage());
        verifyNoInteractions(emailCaptchaManager, passwordEncoder, notificationService);
        verify(userRepository, never()).save(any(SysUser.class));
    }

    @Test
    void shouldRejectResetPasswordWhenEmailCaptchaWrongOrExpired() {
        ResetPasswordRequest request = new ResetPasswordRequest(
                "reset@example.com", "000000", "new-password", "new-password");
        SysUser user = baseUser(USER_ID, "alice");
        when(userRepository.findByEmail("reset@example.com")).thenReturn(Optional.of(user));
        when(emailCaptchaManager.verifyCaptcha("RESET", "reset@example.com", "000000"))
                .thenReturn(false);

        assertThatThrownBy(() -> authService.resetPassword(request, httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailCaptchaError().getMessage());
        verifyNoInteractions(passwordEncoder, notificationService);
        verify(userRepository, never()).save(any(SysUser.class));
    }

    // ======================== helpers ========================

    private SysUser baseUser(Long id, String username) {
        SysUser user = SysUser.builder()
                .id(id)
                .username(username)
                .password("encoded-password")
                .mobile("13800000000")
                .avatar("bot")
                .isDeleted(false)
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

    private AchievementSettlementResult settlement() {
        return AchievementSettlementResult.builder()
                .expGained(5)
                .dailyExpToday(5)
                .dailyExpLimit(150)
                .level(LevelInfoVO.builder().currentLevel(1).build())
                .badgesUnlocked(List.of())
                .build();
    }
}
