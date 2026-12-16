package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.dto.admin.SystemConfigUpdateRequest;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.service.AdminSystemService;
import com.yx.fridgebutler.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminSystemController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminSystemControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminSystemService adminSystemService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminCanUpdateSystemConfig() throws Exception {
        String body = """
                {
                  "announcement": "系统维护通知",
                  "systemDescription": "冰箱管家",
                  "registerOpen": false,
                  "aiChatOpen": true,
                  "requireActivationKey": true,
                  "adminEmail": "admin@example.com"
                }
                """;

        mockMvc.perform(put("/admin/system/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        ArgumentCaptor<SystemConfigUpdateRequest> captor =
                ArgumentCaptor.forClass(SystemConfigUpdateRequest.class);
        verify(adminSystemService).updateSystemConfig(captor.capture());
        SystemConfigUpdateRequest request = captor.getValue();
        assertThat(request.getAnnouncement()).isEqualTo("系统维护通知");
        assertThat(request.getSystemDescription()).isEqualTo("冰箱管家");
        assertThat(request.getRegisterOpen()).isFalse();
        assertThat(request.getAiChatOpen()).isTrue();
        assertThat(request.getRequireActivationKey()).isTrue();
        assertThat(request.getAdminEmail()).isEqualTo("admin@example.com");
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void invalidEmailIsRejectedBeforeService() throws Exception {
        mockMvc.perform(put("/admin/system/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adminEmail\":\"admin@\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(adminSystemService);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void overlongAnnouncementIsRejectedBeforeService() throws Exception {
        String body = "{\"announcement\":\"" + "公".repeat(5001) + "\"}";

        mockMvc.perform(put("/admin/system/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(adminSystemService);
    }

    @Test
    @WithMockUser(roles = "USER")
    void ordinaryUserCannotUpdateSystemConfig() throws Exception {
        mockMvc.perform(put("/admin/system/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aiChatOpen\":false}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(adminSystemService);
    }
}
