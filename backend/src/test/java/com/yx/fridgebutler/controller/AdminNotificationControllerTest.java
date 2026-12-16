package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.notification.ImportantNoticeVO;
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

@WebMvcTest(AdminNotificationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminNotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminGetsRealTotalForImportantNotices() throws Exception {
        ImportantNoticeVO notice = ImportantNoticeVO.builder()
                .id(1L)
                .title("系统维护")
                .status("ACTIVE")
                .build();
        when(notificationService.listImportantNotices(1, 10)).thenReturn(List.of(notice));
        when(notificationService.countActiveImportantNotices()).thenReturn(12L);

        mockMvc.perform(get("/admin/notification/important")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.list.length()").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value(1))
                .andExpect(jsonPath("$.data.list[0].title").value("系统维护"))
                .andExpect(jsonPath("$.data.total").value(12));

        verify(notificationService).listImportantNotices(1, 10);
        verify(notificationService).countActiveImportantNotices();
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminPaginationOutOfRangeIsRejected() throws Exception {
        mockMvc.perform(get("/admin/notification/important").param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/admin/notification/important").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(notificationService);
    }

    @Test
    @WithMockUser(roles = "USER")
    void ordinaryUserCannotListImportantNotices() throws Exception {
        mockMvc.perform(get("/admin/notification/important"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(notificationService);
    }
}
