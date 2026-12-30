package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.dto.report.DailyReportSettingUpdateRequest;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.DailyReportUnsubscribeTokenProvider;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.service.DailyReportSettingService;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.vo.report.DailyReportSettingVO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 每日冰箱报告控制器测试。
 */
@WebMvcTest(DailyReportController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class DailyReportControllerTest {

    private static final Long USER_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DailyReportSettingService dailyReportSettingService;

    @MockitoBean
    private DailyReportUnsubscribeTokenProvider tokenProvider;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void shouldReturnSettingForCurrentUser() throws Exception {
        try (MockedStatic<UserContextUtil> mocked = mockStatic(UserContextUtil.class)) {
            mocked.when(UserContextUtil::getCurrentUserId).thenReturn(USER_ID);
            when(dailyReportSettingService.getSettingVO(USER_ID))
                    .thenReturn(DailyReportSettingVO.builder().enabled(true).build());

            mockMvc.perform(get("/report/setting"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.enabled").value(true));
        }
    }

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void shouldUpdateSetting() throws Exception {
        try (MockedStatic<UserContextUtil> mocked = mockStatic(UserContextUtil.class)) {
            mocked.when(UserContextUtil::getCurrentUserId).thenReturn(USER_ID);

            mockMvc.perform(put("/report/setting")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"enabled\":false}"))
                    .andExpect(status().isOk());

            ArgumentCaptor<DailyReportSettingUpdateRequest> captor =
                    ArgumentCaptor.forClass(DailyReportSettingUpdateRequest.class);
            verify(dailyReportSettingService).updateSetting(eq(USER_ID), captor.capture());
            assertThat(captor.getValue().getEnabled()).isFalse();
        }
    }

    @Test
    void shouldRejectAnonymousSettingAccess() throws Exception {
        mockMvc.perform(get("/report/setting"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldUnsubscribeAnonymouslyWithValidToken() throws Exception {
        when(tokenProvider.parseUserId("valid-token")).thenReturn(Optional.of(USER_ID));

        mockMvc.perform(post("/report/unsubscribe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"valid-token\"}"))
                .andExpect(status().isOk());

        verify(dailyReportSettingService).disable(USER_ID);
    }

    @Test
    void shouldRejectInvalidUnsubscribeToken() throws Exception {
        when(tokenProvider.parseUserId("bad-token")).thenReturn(Optional.empty());

        mockMvc.perform(post("/report/unsubscribe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"bad-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("链接无效或已过期"));

        verify(dailyReportSettingService, never()).disable(any());
    }
}
