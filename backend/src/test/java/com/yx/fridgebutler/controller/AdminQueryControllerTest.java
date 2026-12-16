package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.dto.admin.ActivationKeyQueryRequest;
import com.yx.fridgebutler.dto.admin.AdminLogQueryRequest;
import com.yx.fridgebutler.dto.admin.AdminUserQueryRequest;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.service.AdminActivationKeyService;
import com.yx.fridgebutler.service.AdminLogService;
import com.yx.fridgebutler.service.AdminUserService;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.PageResult;
import com.yx.fridgebutler.vo.admin.ActivationKeyVO;
import com.yx.fridgebutler.vo.admin.AdminLogVO;
import com.yx.fridgebutler.vo.admin.AdminUserVO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AdminUserController.class, AdminLogController.class, AdminActivationKeyController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminQueryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminUserService adminUserService;

    @MockitoBean
    private AdminLogService adminLogService;

    @MockitoBean
    private AdminActivationKeyService adminActivationKeyService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void adminQueriesRejectOutOfRangePagination() throws Exception {
        mockMvc.perform(get("/admin/users").param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/admin/users").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/admin/logs").param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/admin/logs").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/admin/activation-keys").param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/admin/activation-keys").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(adminUserService, adminLogService, adminActivationKeyService);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void adminQueriesAcceptBoundaryPagination() throws Exception {
        when(adminUserService.getUserList(any(AdminUserQueryRequest.class)))
                .thenReturn(Page.<AdminUserVO>empty());
        when(adminLogService.getLogList(any(AdminLogQueryRequest.class)))
                .thenReturn(PageResult.<AdminLogVO>of(List.of(), 0L));
        when(adminActivationKeyService.getKeyList(any(ActivationKeyQueryRequest.class)))
                .thenReturn(Page.<ActivationKeyVO>empty());

        mockMvc.perform(get("/admin/users").param("page", "1").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/admin/logs").param("page", "1").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/admin/activation-keys").param("page", "1").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        ArgumentCaptor<AdminUserQueryRequest> userCaptor = ArgumentCaptor.forClass(AdminUserQueryRequest.class);
        verify(adminUserService).getUserList(userCaptor.capture());
        assertThat(userCaptor.getValue().getPage()).isEqualTo(1);
        assertThat(userCaptor.getValue().getSize()).isEqualTo(100);

        ArgumentCaptor<AdminLogQueryRequest> logCaptor = ArgumentCaptor.forClass(AdminLogQueryRequest.class);
        verify(adminLogService).getLogList(logCaptor.capture());
        assertThat(logCaptor.getValue().getPage()).isEqualTo(1);
        assertThat(logCaptor.getValue().getSize()).isEqualTo(100);

        ArgumentCaptor<ActivationKeyQueryRequest> keyCaptor = ArgumentCaptor.forClass(ActivationKeyQueryRequest.class);
        verify(adminActivationKeyService).getKeyList(keyCaptor.capture());
        assertThat(keyCaptor.getValue().getPage()).isEqualTo(1);
        assertThat(keyCaptor.getValue().getSize()).isEqualTo(100);
    }
}
