package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.WechatMiniProgramProperties;
import com.yx.fridgebutler.dto.auth.WechatBindEmailCaptchaRequest;
import com.yx.fridgebutler.dto.auth.WechatBindEmailRequest;
import com.yx.fridgebutler.dto.auth.WechatLoginRequest;
import com.yx.fridgebutler.dto.auth.WechatRegisterRequest;
import com.yx.fridgebutler.dto.wechat.WechatSession;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AuthLoginService;
import com.yx.fridgebutler.service.EmailService;
import com.yx.fridgebutler.service.WechatAccountBindingService;
import com.yx.fridgebutler.service.WechatMiniProgramClient;
import com.yx.fridgebutler.util.EmailCaptchaManager;
import com.yx.fridgebutler.util.WechatBindTicketManager;
import com.yx.fridgebutler.util.WechatRateLimiter;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.auth.WechatLoginVO;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WechatAuthServiceImplTest {

    private static final String APP_ID = "wx-app";
    private static final String APP_SECRET = "test-placeholder-secret";
    private static final String OPENID = "openid-1";
    private static final String TICKET = "ticket-1";
    private static final String EMAIL = "user@example.com";
    private static final String CAPTCHA_TYPE = "WECHAT_BIND";

    @Mock
    private WechatMiniProgramClient wechatMiniProgramClient;

    @Mock
    private WechatAccountBindingService wechatAccountBindingService;

    @Mock
    private WechatBindTicketManager bindTicketManager;

    @Mock
    private WechatRateLimiter wechatRateLimiter;

    @Mock
    private AuthLoginService authLoginService;

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private SysRoleRepository roleRepository;

    @Mock
    private EmailCaptchaManager emailCaptchaManager;

    @Mock
    private EmailService emailService;

    @Mock
    private HttpServletRequest httpRequest;

    private WechatMiniProgramProperties properties;
    private WechatAuthServiceImpl wechatAuthService;

    @BeforeEach
    void setUp() {
        properties = new WechatMiniProgramProperties();
        properties.setEnabled(true);
        properties.setAppId(APP_ID);
        properties.setAppSecret(APP_SECRET);
        wechatAuthService = new WechatAuthServiceImpl();
        ReflectionTestUtils.setField(wechatAuthService, "properties", properties);
        ReflectionTestUtils.setField(wechatAuthService, "wechatMiniProgramClient", wechatMiniProgramClient);
        ReflectionTestUtils.setField(wechatAuthService, "wechatAccountBindingService", wechatAccountBindingService);
        ReflectionTestUtils.setField(wechatAuthService, "bindTicketManager", bindTicketManager);
        ReflectionTestUtils.setField(wechatAuthService, "wechatRateLimiter", wechatRateLimiter);
        ReflectionTestUtils.setField(wechatAuthService, "authLoginService", authLoginService);
        ReflectionTestUtils.setField(wechatAuthService, "userRepository", userRepository);
        ReflectionTestUtils.setField(wechatAuthService, "roleRepository", roleRepository);
        ReflectionTestUtils.setField(wechatAuthService, "emailCaptchaManager", emailCaptchaManager);
        ReflectionTestUtils.setField(wechatAuthService, "emailService", emailService);
    }

    // ======================== login ========================

    @Test
    void shouldRejectLoginWhenRateLimited() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(false);

        assertThatThrownBy(() -> wechatAuthService.login(new WechatLoginRequest("code-1"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatRateLimited().getMessage());

        verifyNoInteractions(wechatMiniProgramClient, wechatAccountBindingService,
                bindTicketManager, authLoginService);
    }

    @Test
    void shouldRejectLoginWhenWechatDisabled() {
        properties.setEnabled(false);
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);

        assertThatThrownBy(() -> wechatAuthService.login(new WechatLoginRequest("code-1"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatDisabled().getMessage());

        verifyNoInteractions(wechatMiniProgramClient, wechatAccountBindingService,
                bindTicketManager, authLoginService);
    }

    @Test
    void shouldRejectLoginWhenWechatConfigIncomplete() {
        properties.setAppSecret(" ");
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);

        assertThatThrownBy(() -> wechatAuthService.login(new WechatLoginRequest("code-1"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatConfigError().getMessage());

        verifyNoInteractions(wechatMiniProgramClient, wechatAccountBindingService,
                bindTicketManager, authLoginService);
    }

    @Test
    void shouldLoginBoundUserWithoutRequiringAccountBinding() {
        SysUser user = user();
        SysRole role = role();
        LoginVO loginVO = LoginVO.builder().token("token-value").userId(user.getId()).build();
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(wechatMiniProgramClient.code2Session("code-1"))
                .thenReturn(new WechatSession(OPENID, "union-1"));
        when(wechatAccountBindingService.findBoundAccount(APP_ID, OPENID))
                .thenReturn(Optional.of(new WechatAccountBindingService.BoundAccount(user, role)));
        when(authLoginService.completeLogin(user, role, true, true)).thenReturn(loginVO);

        WechatLoginVO result = wechatAuthService.login(new WechatLoginRequest("code-1"), httpRequest);

        assertThat(result.getNeedBindAccount()).isFalse();
        assertThat(result.getLogin()).isSameAs(loginVO);
        assertThat(result.getBindTicket()).isNull();
        assertThat(result.getBindTicketExpireTime()).isNull();
        verify(bindTicketManager, never()).create(anyString(), anyString(), any());
    }

    @Test
    void shouldReturnBindTicketWhenOpenidUnboundAndNotCreateUser() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(wechatMiniProgramClient.code2Session("code-2"))
                .thenReturn(new WechatSession("openid-2", "union-2"));
        when(wechatAccountBindingService.findBoundAccount(APP_ID, "openid-2"))
                .thenReturn(Optional.empty());
        WechatBindTicketManager.BindTicket ticket = new WechatBindTicketManager.BindTicket(
                "ticket-abc", APP_ID, "openid-2", "union-2", 1790000000000L);
        when(bindTicketManager.create(APP_ID, "openid-2", "union-2")).thenReturn(ticket);

        WechatLoginVO result = wechatAuthService.login(new WechatLoginRequest("code-2"), httpRequest);

        assertThat(result.getNeedBindAccount()).isTrue();
        assertThat(result.getBindTicket()).isEqualTo("ticket-abc");
        assertThat(result.getBindTicketExpireTime()).isEqualTo(1790000000000L);
        assertThat(result.getLogin()).isNull();
        verify(wechatAccountBindingService, never()).registerWithUsername(anyString(), anyString(), any(), anyString());
        verify(wechatAccountBindingService, never()).bindByEmail(anyString(), anyString(), any(), anyString());
        verifyNoInteractions(authLoginService);
    }

    @Test
    void shouldPropagateWechatLoginFailureFromClient() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(wechatMiniProgramClient.code2Session("bad-code"))
                .thenThrow(BusinessException.wechatLoginFailed());

        assertThatThrownBy(() -> wechatAuthService.login(new WechatLoginRequest("bad-code"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatLoginFailed().getMessage());

        verifyNoInteractions(wechatAccountBindingService, bindTicketManager, authLoginService);
    }

    // ======================== sendBindEmailCaptcha ========================

    @Test
    void shouldRejectSendBindEmailCaptchaWhenRateLimited() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(false);

        assertThatThrownBy(() -> wechatAuthService.sendBindEmailCaptcha(
                new WechatBindEmailCaptchaRequest(TICKET, EMAIL), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatRateLimited().getMessage());

        verifyNoInteractions(bindTicketManager, emailCaptchaManager, emailService);
    }

    @Test
    void shouldRejectSendBindEmailCaptchaWhenTicketInvalid() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(null);

        assertThatThrownBy(() -> wechatAuthService.sendBindEmailCaptcha(
                new WechatBindEmailCaptchaRequest(TICKET, EMAIL), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatBindTicketInvalid().getMessage());

        verifyNoInteractions(emailCaptchaManager, emailService);
    }

    @Test
    void shouldSendBindEmailCaptchaForEligibleNormalUser() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(emailCaptchaManager.generateCaptcha(CAPTCHA_TYPE, EMAIL)).thenReturn("123456");
        SysUser user = user();
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role()));

        wechatAuthService.sendBindEmailCaptcha(new WechatBindEmailCaptchaRequest(TICKET, "  User@Example.COM "), httpRequest);

        verify(emailCaptchaManager).generateCaptcha(CAPTCHA_TYPE, EMAIL);
        verify(emailService).sendTemplateMail(EMAIL, EmailTemplate.WECHAT_BIND_CAPTCHA, "123456");
    }

    @Test
    void shouldReturnGenericSuccessWithoutSendingForUnknownOrAdminEmail() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(emailCaptchaManager.generateCaptcha(CAPTCHA_TYPE, EMAIL)).thenReturn("123456");
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        wechatAuthService.sendBindEmailCaptcha(new WechatBindEmailCaptchaRequest(TICKET, EMAIL), httpRequest);

        verify(emailCaptchaManager).generateCaptcha(CAPTCHA_TYPE, EMAIL);
        verify(emailService, never()).sendTemplateMail(anyString(), any(EmailTemplate.class), any());
    }

    @Test
    void shouldNotSendBindEmailCaptchaWhenAccountRoleIsNotNormal() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(emailCaptchaManager.generateCaptcha(CAPTCHA_TYPE, EMAIL)).thenReturn("123456");
        SysUser admin = user();
        admin.setRoleId(1L);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(admin));
        when(roleRepository.findById(1L)).thenReturn(Optional.of(
                SysRole.builder().id(1L).roleCode("SUPER_ADMIN").roleName("超级管理员").build()));

        wechatAuthService.sendBindEmailCaptcha(new WechatBindEmailCaptchaRequest(TICKET, EMAIL), httpRequest);

        verify(emailService, never()).sendTemplateMail(anyString(), any(EmailTemplate.class), any());
    }

    @Test
    void shouldRejectSendBindEmailCaptchaWhenEmailServiceDisabled() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(emailService.isEmailEnabled()).thenReturn(false);

        assertThatThrownBy(() -> wechatAuthService.sendBindEmailCaptcha(
                new WechatBindEmailCaptchaRequest(TICKET, EMAIL), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailSendFailed().getMessage());

        verifyNoInteractions(emailCaptchaManager);
    }

    @Test
    void shouldRejectSendBindEmailCaptchaWhenTooFrequent() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(emailCaptchaManager.generateCaptcha(CAPTCHA_TYPE, EMAIL))
                .thenThrow(new IllegalStateException("发送过于频繁"));

        assertThatThrownBy(() -> wechatAuthService.sendBindEmailCaptcha(
                new WechatBindEmailCaptchaRequest(TICKET, EMAIL), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailSendTooFrequent().getMessage());

        verify(emailService, never()).sendTemplateMail(anyString(), any(EmailTemplate.class), any());
    }

    // ======================== bindEmail ========================

    @Test
    void shouldRejectBindEmailWhenTicketInvalid() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid("bad-ticket")).thenReturn(null);

        assertThatThrownBy(() -> wechatAuthService.bindEmail(
                new WechatBindEmailRequest("bad-ticket", EMAIL, "123456"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatBindTicketInvalid().getMessage());

        verifyNoInteractions(emailCaptchaManager, wechatAccountBindingService, authLoginService);
    }

    @Test
    void shouldRejectBindEmailWhenTicketBelongsToOtherApp() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(new WechatBindTicketManager.BindTicket(
                TICKET, "other-app", OPENID, null, 1790000000000L));

        assertThatThrownBy(() -> wechatAuthService.bindEmail(
                new WechatBindEmailRequest(TICKET, EMAIL, "123456"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatBindTicketInvalid().getMessage());

        verifyNoInteractions(emailCaptchaManager, wechatAccountBindingService, authLoginService);
    }

    @Test
    void shouldRecordAttemptWhenEmailCaptchaInvalid() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(emailCaptchaManager.verifyCaptcha(CAPTCHA_TYPE, EMAIL, "000000")).thenReturn(false);

        assertThatThrownBy(() -> wechatAuthService.bindEmail(
                new WechatBindEmailRequest(TICKET, " User@Example.COM ", "000000"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailCaptchaError().getMessage());

        verify(emailCaptchaManager).verifyCaptcha(CAPTCHA_TYPE, EMAIL, "000000");
        verify(bindTicketManager).recordAttempt(TICKET);
        verify(bindTicketManager, never()).consume(TICKET);
        verifyNoInteractions(wechatAccountBindingService, authLoginService);
    }

    @Test
    void shouldBindEmailConsumeTicketAndCompleteLogin() {
        SysUser user = user();
        SysRole role = role();
        LoginVO loginVO = LoginVO.builder().token("token-value").userId(user.getId()).build();
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(emailCaptchaManager.verifyCaptcha(CAPTCHA_TYPE, EMAIL, "123456")).thenReturn(true);
        when(wechatAccountBindingService.bindByEmail(APP_ID, OPENID, "union-1", EMAIL))
                .thenReturn(new WechatAccountBindingService.BoundAccount(user, role));
        when(bindTicketManager.consume(TICKET)).thenReturn(true);
        when(authLoginService.completeLogin(user, role, true, true)).thenReturn(loginVO);

        LoginVO result = wechatAuthService.bindEmail(
                new WechatBindEmailRequest(TICKET, " User@Example.COM ", "123456"), httpRequest);

        assertThat(result).isSameAs(loginVO);
        verify(wechatAccountBindingService).bindByEmail(APP_ID, OPENID, "union-1", EMAIL);
        verify(bindTicketManager).consume(TICKET);
        verify(authLoginService).completeLogin(user, role, true, true);
    }

    @Test
    void shouldNotConsumeTicketWhenEmailBindingConflictOccurs() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(emailCaptchaManager.verifyCaptcha(CAPTCHA_TYPE, EMAIL, "123456")).thenReturn(true);
        when(wechatAccountBindingService.bindByEmail(APP_ID, OPENID, "union-1", EMAIL))
                .thenThrow(BusinessException.wechatEmailBoundOther());

        assertThatThrownBy(() -> wechatAuthService.bindEmail(
                new WechatBindEmailRequest(TICKET, EMAIL, "123456"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatEmailBoundOther().getMessage());

        verify(bindTicketManager, never()).consume(TICKET);
        verifyNoInteractions(authLoginService);
    }

    // ======================== register ========================

    @Test
    void shouldRegisterWithUsernameConsumeTicketAndCompleteLogin() {
        SysUser user = user();
        SysRole role = role();
        LoginVO loginVO = LoginVO.builder().token("token-value").userId(user.getId()).build();
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(wechatAccountBindingService.registerWithUsername(APP_ID, OPENID, "union-1", "new-user"))
                .thenReturn(new WechatAccountBindingService.BoundAccount(user, role));
        when(bindTicketManager.consume(TICKET)).thenReturn(true);
        when(authLoginService.completeLogin(user, role, true, true)).thenReturn(loginVO);

        LoginVO result = wechatAuthService.register(
                new WechatRegisterRequest(TICKET, "  new-user  "), httpRequest);

        assertThat(result).isSameAs(loginVO);
        verify(wechatAccountBindingService).registerWithUsername(APP_ID, OPENID, "union-1", "new-user");
        verify(bindTicketManager).consume(TICKET);
        verify(authLoginService).completeLogin(user, role, true, true);
    }

    @Test
    void shouldNotConsumeTicketWhenRegisterUsernameExists() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(wechatAccountBindingService.registerWithUsername(APP_ID, OPENID, "union-1", "existing"))
                .thenThrow(BusinessException.registerUserExist());

        assertThatThrownBy(() -> wechatAuthService.register(
                new WechatRegisterRequest(TICKET, "existing"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerUserExist().getMessage());

        verify(bindTicketManager, never()).consume(TICKET);
        verifyNoInteractions(authLoginService);
    }

    private WechatBindTicketManager.BindTicket validTicket() {
        return new WechatBindTicketManager.BindTicket(
                TICKET, APP_ID, OPENID, "union-1", 1790000000000L);
    }

    private SysUser user() {
        SysUser user = SysUser.builder()
                .id(31L)
                .username("wx_user")
                .password("encoded-password")
                .email(EMAIL)
                .avatar("ice")
                .isDeleted(false)
                .isActivated(true)
                .guideCompleted(false)
                .build();
        user.setRoleId(2L);
        return user;
    }

    private SysRole role() {
        return SysRole.builder().id(2L).roleCode("USER").roleName("普通用户").build();
    }
}
