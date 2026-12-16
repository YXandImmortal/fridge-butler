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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 接口文档安全访问测试。
 * <p>验证文档开关关闭时，未认证访问 OpenAPI 文档与 Swagger UI 均被拒绝。</p>
 */
@WebMvcTest(controllers = AdminUserController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
@TestPropertySource(properties = {
        "springdoc.api-docs.enabled=false",
        "springdoc.swagger-ui.enabled=false"
})
class OpenApiSecurityTest {

    /** MockMvc 测试客户端 */
    @Autowired
    private MockMvc mockMvc;

    /** 管理员用户服务 Mock */
    @MockitoBean
    private AdminUserService adminUserService;

    /** JWT 工具 Mock */
    @MockitoBean
    private JwtUtil jwtUtil;

    /** 操作日志仓储 Mock */
    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    /**
     * 文档开关关闭时，未认证访问 /v3/api-docs 应返回 401。
     *
     * @throws Exception 请求异常
     */
    @Test
    void openApiDocsRequireAuthenticationWhenDisabled() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());
    }

    /**
     * 文档开关关闭时，未认证访问 Swagger UI 应返回 401。
     *
     * @throws Exception 请求异常
     */
    @Test
    void swaggerUiRequiresAuthenticationWhenDisabled() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isUnauthorized());
    }
}
