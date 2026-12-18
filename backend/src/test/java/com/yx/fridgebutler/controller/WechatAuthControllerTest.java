package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.dto.auth.WechatBindPhoneRequest;
import com.yx.fridgebutler.dto.auth.WechatLoginRequest;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.service.WechatAuthService;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.auth.WechatLoginVO;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WechatAuthController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class WechatAuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WechatAuthService wechatAuthService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    void loginEndpointIsPublicAndReturnsBindTicketResponse() throws Exception {
        when(wechatAuthService.login(any(WechatLoginRequest.class), any(HttpServletRequest.class)))
                .thenReturn(WechatLoginVO.builder()
                        .needBindPhone(true)
                        .bindTicket("bind-ticket")
                        .bindTicketExpireTime(1790000000000L)
                        .build());

        mockMvc.perform(post("/auth/wechat/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"login-code\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.needBindPhone").value(true))
                .andExpect(jsonPath("$.data.bindTicket").value("bind-ticket"))
                .andExpect(jsonPath("$.data.bindTicketExpireTime").value(1790000000000L))
                .andExpect(jsonPath("$.data.login").doesNotExist());

        verify(wechatAuthService).login(any(WechatLoginRequest.class), any(HttpServletRequest.class));
    }

    @Test
    void bindPhoneEndpointIsPublicAndReturnsLoginResponse() throws Exception {
        when(wechatAuthService.bindPhone(any(WechatBindPhoneRequest.class), any(HttpServletRequest.class)))
                .thenReturn(LoginVO.builder()
                        .token("login-token")
                        .userId(7L)
                        .needActivation(false)
                        .isActivated(true)
                        .build());

        mockMvc.perform(post("/auth/wechat/bind-phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bindTicket\":\"bind-ticket\",\"phoneCode\":\"phone-code\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token").value("login-token"))
                .andExpect(jsonPath("$.data.userId").value(7))
                .andExpect(jsonPath("$.data.needActivation").value(false));

        verify(wechatAuthService).bindPhone(any(WechatBindPhoneRequest.class), any(HttpServletRequest.class));
    }

    @Test
    void loginRejectsBlankCodeBeforeCallingService() throws Exception {
        mockMvc.perform(post("/auth/wechat/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(wechatAuthService);
    }

    @Test
    void bindPhoneRejectsInvalidTicketWithBusinessError() throws Exception {
        when(wechatAuthService.bindPhone(any(WechatBindPhoneRequest.class), any(HttpServletRequest.class)))
                .thenThrow(BusinessException.wechatBindTicketInvalid());

        mockMvc.perform(post("/auth/wechat/bind-phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bindTicket\":\"bad-ticket\",\"phoneCode\":\"phone-code\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("绑定票据无效或已过期"));
    }

    @Test
    void otherBusinessEndpointsStillRequireAuthentication() throws Exception {
        mockMvc.perform(get("/fridge/list"))
                .andExpect(status().isUnauthorized());
    }
}
