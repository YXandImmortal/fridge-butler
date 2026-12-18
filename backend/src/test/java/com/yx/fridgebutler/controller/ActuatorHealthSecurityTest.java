package com.yx.fridgebutler.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Actuator 健康端点安全与暴露范围集成测试。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:actuator_health_security;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        "jwt.expiration=3600000",
        "jwt.remember-me-expiration=2592000000",
        "spring.mail.host=localhost",
        "spring.mail.port=2525",
        "spring.mail.username=test",
        "spring.mail.password=test",
        "spring.mail.properties.mail.smtp.auth=false",
        "spring.mail.properties.mail.smtp.starttls.enable=false",
        "system.admin.auto-init.enabled=false",
        "system.data.init.enabled=false",
        "system.role.init.enabled=false",
        "system.badge.retrofit.enabled=false",
        "springdoc.api-docs.enabled=false",
        "springdoc.swagger-ui.enabled=false",
        "logging.level.com.yx.fridgebutler=WARN"
})
@AutoConfigureMockMvc
class ActuatorHealthSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void livenessIsPublicAndOmitsDetails() throws Exception {
        MvcResult result = mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andReturn();

        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).doesNotContain("details").doesNotContain("components");
    }

    @Test
    void readinessIsPublicAndOmitsDetails() throws Exception {
        MvcResult result = mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andReturn();

        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).doesNotContain("details").doesNotContain("components");
    }

    @Test
    void anonymousCannotAccessDetailedHealth() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void ordinaryUserCannotAccessDetailedHealth() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminCanAccessDetailedHealthWithCustomComponents() throws Exception {
        MvcResult result = mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").exists())
                .andReturn();

        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).contains("database", "disk", "memory", "api", "ai", "mail");
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminCanAccessHealthOverviewWithSixComponents() throws Exception {
        mockMvc.perform(get("/admin/health/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.overallStatus").exists())
                .andExpect(jsonPath("$.data.summary.up").exists())
                .andExpect(jsonPath("$.data.systemInfo.systemName").value("智鲜·引擎"))
                .andExpect(jsonPath("$.data.components.length()").value(6));
    }

    @Test
    void anonymousCannotAccessActuatorInfoOrUnexposedEndpoints() throws Exception {
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void unexposedActuatorEndpointsReturnNotFound() throws Exception {
        MvcResult metricsResult = mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("资源不存在"))
                .andReturn();
        assertThat(metricsResult.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("\"names\"");

        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));

        mockMvc.perform(post("/actuator/shutdown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void exposedInfoEndpointRemainsAvailable() throws Exception {
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void unknownActuatorSubpathsReturnNotFound() throws Exception {
        mockMvc.perform(get("/actuator/not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("资源不存在"));

        mockMvc.perform(get("/actuator/health/not-exist"))
                .andExpect(status().isNotFound());
    }

    @Test
    void anonymousCannotAccessActuatorDiscoveryRoot() throws Exception {
        mockMvc.perform(get("/actuator"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void ordinaryUserCannotAccessActuatorDiscoveryRoot() throws Exception {
        mockMvc.perform(get("/actuator"))
                .andExpect(status().isForbidden());
    }
}
