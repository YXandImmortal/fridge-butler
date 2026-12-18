package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.health.HealthOverviewService;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.admin.SystemHealthComponentVO;
import com.yx.fridgebutler.vo.admin.SystemHealthOverviewVO;
import com.yx.fridgebutler.vo.admin.SystemHealthSummaryVO;
import com.yx.fridgebutler.vo.admin.SystemHealthSystemInfoVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 管理员系统健康控制器安全与响应测试。
 */
@WebMvcTest(AdminHealthController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminHealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthOverviewService healthOverviewService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminCanGetHealthOverview() throws Exception {
        when(healthOverviewService.getOverview()).thenReturn(SystemHealthOverviewVO.builder()
                .overallStatus("UP")
                .score(100.0)
                .checkedAt("2026-12-16 10:00:00")
                .summary(SystemHealthSummaryVO.builder().up(6).build())
                .systemInfo(SystemHealthSystemInfoVO.builder()
                        .systemName("智鲜·引擎")
                        .version("release 1.0.0")
                        .profile("dev")
                        .buildTime("20261218-01")
                        .uptimeSeconds(120)
                        .build())
                .components(List.of(SystemHealthComponentVO.builder()
                        .key("database")
                        .name("数据库")
                        .status("UP")
                        .message("数据库连接正常")
                        .details(Map.of("latencyMs", 5))
                        .checkedAt("2026-12-16 10:00:00")
                        .build()))
                .build());

        mockMvc.perform(get("/admin/health/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.overallStatus").value("UP"))
                .andExpect(jsonPath("$.data.score").value(100.0))
                .andExpect(jsonPath("$.data.components[0].key").value("database"));

        verify(healthOverviewService).getOverview();
    }

    @Test
    @WithMockUser(roles = "USER")
    void ordinaryUserCannotGetHealthOverview() throws Exception {
        mockMvc.perform(get("/admin/health/overview"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(healthOverviewService);
    }

    @Test
    void anonymousCannotGetHealthOverview() throws Exception {
        mockMvc.perform(get("/admin/health/overview"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(healthOverviewService);
    }
}
