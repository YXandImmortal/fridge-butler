package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.service.AdminUserService;
import com.yx.fridgebutler.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminUserController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminUserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminUserService adminUserService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminCanDisableUser() throws Exception {
        mockMvc.perform(put("/admin/users/2/status").param("status", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(adminUserService).updateUserStatus(2L, false);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminCanEnableUser() throws Exception {
        mockMvc.perform(put("/admin/users/2/status").param("status", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(adminUserService).updateUserStatus(2L, true);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void missingOrInvalidStatusIsRejected() throws Exception {
        mockMvc.perform(put("/admin/users/2/status"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(put("/admin/users/2/status").param("status", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(adminUserService);
    }
}
