package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.WechatMiniProgramProperties;
import com.yx.fridgebutler.dto.auth.WechatBindPhoneRequest;
import com.yx.fridgebutler.dto.auth.WechatLoginRequest;
import com.yx.fridgebutler.dto.wechat.WechatSession;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.service.AuthLoginService;
import com.yx.fridgebutler.service.WechatAccountBindingService;
import com.yx.fridgebutler.service.WechatMiniProgramClient;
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
    private static final String MOBILE = "13900000001";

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
    void shouldLoginBoundUserWithoutRequiringBindPhone() {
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

        assertThat(result.getNeedBindPhone()).isFalse();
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

        assertThat(result.getNeedBindPhone()).isTrue();
        assertThat(result.getBindTicket()).isEqualTo("ticket-abc");
        assertThat(result.getBindTicketExpireTime()).isEqualTo(1790000000000L);
        assertThat(result.getLogin()).isNull();
        verify(wechatAccountBindingService, never()).bindOrCreate(anyString(), anyString(), any(), anyString());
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

    // ======================== bindPhone ========================

    @Test
    void shouldRejectBindPhoneWhenRateLimited() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(false);

        assertThatThrownBy(() -> wechatAuthService.bindPhone(
                new WechatBindPhoneRequest(TICKET, "phone-code-1"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatRateLimited().getMessage());

        verifyNoInteractions(wechatMiniProgramClient, wechatAccountBindingService,
                bindTicketManager, authLoginService);
    }

    @Test
    void shouldRejectBindPhoneWhenTicketInvalid() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid("bad-ticket")).thenReturn(null);

        assertThatThrownBy(() -> wechatAuthService.bindPhone(
                new WechatBindPhoneRequest("bad-ticket", "phone-code-1"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatBindTicketInvalid().getMessage());

        verifyNoInteractions(wechatMiniProgramClient, wechatAccountBindingService, authLoginService);
    }

    @Test
    void shouldRejectBindPhoneWhenTicketBelongsToOtherApp() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(new WechatBindTicketManager.BindTicket(
                TICKET, "other-app", OPENID, null, 1790000000000L));

        assertThatThrownBy(() -> wechatAuthService.bindPhone(
                new WechatBindPhoneRequest(TICKET, "phone-code-1"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatBindTicketInvalid().getMessage());

        verifyNoInteractions(wechatMiniProgramClient, wechatAccountBindingService, authLoginService);
    }

    @Test
    void shouldRecordAttemptAndPropagateWhenPhoneCodeFails() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(wechatMiniProgramClient.getPhoneNumber("phone-code-1"))
                .thenThrow(BusinessException.wechatPhoneFailed());

        assertThatThrownBy(() -> wechatAuthService.bindPhone(
                new WechatBindPhoneRequest(TICKET, "phone-code-1"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatPhoneFailed().getMessage());

        verify(bindTicketManager).recordAttempt(TICKET);
        verify(bindTicketManager, never()).consume(TICKET);
        verifyNoInteractions(wechatAccountBindingService, authLoginService);
    }

    @Test
    void shouldRejectUnsupportedPhoneNumber() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(wechatMiniProgramClient.getPhoneNumber("phone-code-1")).thenReturn("12345");

        assertThatThrownBy(() -> wechatAuthService.bindPhone(
                new WechatBindPhoneRequest(TICKET, "phone-code-1"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatPhoneUnsupported().getMessage());

        verify(bindTicketManager, never()).consume(TICKET);
        verifyNoInteractions(wechatAccountBindingService, authLoginService);
    }

    @Test
    void shouldBindPhoneConsumeTicketAndCompleteLogin() {
        SysUser user = user();
        SysRole role = role();
        LoginVO loginVO = LoginVO.builder().token("token-value").userId(user.getId()).build();
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(wechatMiniProgramClient.getPhoneNumber("phone-code-1")).thenReturn(MOBILE);
        when(wechatAccountBindingService.bindOrCreate(APP_ID, OPENID, "union-1", MOBILE))
                .thenReturn(new WechatAccountBindingService.BoundAccount(user, role));
        when(bindTicketManager.consume(TICKET)).thenReturn(true);
        when(authLoginService.completeLogin(user, role, true, true)).thenReturn(loginVO);

        LoginVO result = wechatAuthService.bindPhone(
                new WechatBindPhoneRequest(TICKET, "phone-code-1"), httpRequest);

        assertThat(result).isSameAs(loginVO);
        verify(wechatMiniProgramClient).getPhoneNumber("phone-code-1");
        verify(wechatAccountBindingService).bindOrCreate(APP_ID, OPENID, "union-1", MOBILE);
        verify(bindTicketManager).consume(TICKET);
        verify(authLoginService).completeLogin(user, role, true, true);
    }

    @Test
    void shouldNotConsumeTicketWhenBindingConflictOccurs() {
        when(wechatRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(bindTicketManager.findValid(TICKET)).thenReturn(validTicket());
        when(wechatMiniProgramClient.getPhoneNumber("phone-code-1")).thenReturn(MOBILE);
        when(wechatAccountBindingService.bindOrCreate(APP_ID, OPENID, "union-1", MOBILE))
                .thenThrow(BusinessException.wechatPhoneBoundOther());

        assertThatThrownBy(() -> wechatAuthService.bindPhone(
                new WechatBindPhoneRequest(TICKET, "phone-code-1"), httpRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatPhoneBoundOther().getMessage());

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
                .mobile(MOBILE)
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
