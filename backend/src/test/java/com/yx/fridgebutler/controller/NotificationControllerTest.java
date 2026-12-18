package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.notification.NotificationPollVO;
import com.yx.fridgebutler.vo.notification.NotificationSummaryVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void listUsesDefaultPaginationValues() throws Exception {
        when(notificationService.listNotifications(null, null, 1, 20)).thenReturn(List.of());

        mockMvc.perform(get("/notification/list"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(notificationService).listNotifications(null, null, 1, 20);
    }

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void pollReturnsAggregatedData() throws Exception {
        NotificationSummaryVO summary = NotificationSummaryVO.builder().totalUnread(2L).build();
        NotificationPollVO poll = NotificationPollVO.builder()
                .unreadCount(2L)
                .summary(summary)
                .latestImportantNotice(null)
                .build();
        when(notificationService.getPollData()).thenReturn(poll);

        mockMvc.perform(get("/notification/poll"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.unreadCount").value(2))
                .andExpect(jsonPath("$.data.summary.totalUnread").value(2));

        verify(notificationService).getPollData();
    }

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void listRejectsOutOfRangePagination() throws Exception {
        mockMvc.perform(get("/notification/list").param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/notification/list").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(notificationService);
    }
}
