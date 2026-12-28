package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.dto.admin.AiConfigUpdateRequest;
import com.yx.fridgebutler.enums.AiProvider;
import com.yx.fridgebutler.enums.AiScene;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.service.AiConfigService;
import com.yx.fridgebutler.service.AiRequestStatsService;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.admin.AiConfigVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminAiController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminAiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AiConfigService aiConfigService;

    @MockitoBean
    private AiRequestStatsService requestStatsService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminCanReadBothSceneConfigsMasked() throws Exception {
        when(aiConfigService.getConfig(AiScene.CHAT)).thenReturn(AiConfigVO.builder()
                .provider(AiProvider.DEEPSEEK)
                .providerName("DeepSeek")
                .model("deepseek-v4-pro")
                .baseUrl("https://api.deepseek.com")
                .hasApiKey(true)
                .apiKeyMasked("****1234")
                .build());
        when(aiConfigService.getConfig(AiScene.VISION)).thenReturn(AiConfigVO.builder()
                .provider(AiProvider.QWEN)
                .providerName("通义千问")
                .model("qwen3.8-flash")
                .baseUrl("https://dashscope.aliyuncs.com/compatible-mode/v1")
                .hasApiKey(false)
                .apiKeyMasked("")
                .usingDefault(true)
                .build());

        mockMvc.perform(get("/admin/ai/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chat.provider").value("DEEPSEEK"))
                .andExpect(jsonPath("$.data.chat.hasApiKey").value(true))
                .andExpect(jsonPath("$.data.chat.apiKeyMasked").value("****1234"))
                .andExpect(jsonPath("$.data.vision.provider").value("QWEN"))
                .andExpect(jsonPath("$.data.vision.model").value("qwen3.8-flash"))
                .andExpect(jsonPath("$.data.vision.usingDefault").value(true))
                .andExpect(jsonPath("$.data.chat.apiKey").doesNotExist())
                .andExpect(jsonPath("$.data.chat.apiKeyCiphertext").doesNotExist())
                .andExpect(jsonPath("$.data.vision.apiKey").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminCanUpdateEachSceneSeparately() throws Exception {
        when(aiConfigService.updateConfig(eq(AiScene.CHAT), any(AiConfigUpdateRequest.class)))
                .thenReturn(AiConfigVO.builder()
                        .provider(AiProvider.DEEPSEEK)
                        .model("deepseek-flash")
                        .hasApiKey(true)
                        .build());
        when(aiConfigService.updateConfig(eq(AiScene.VISION), any(AiConfigUpdateRequest.class)))
                .thenReturn(AiConfigVO.builder()
                        .provider(AiProvider.QWEN)
                        .model("qwen3.8-flash")
                        .hasApiKey(true)
                        .build());

        mockMvc.perform(put("/admin/ai/config/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"DEEPSEEK\",\"model\":\"deepseek-flash\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.model").value("deepseek-flash"));

        mockMvc.perform(put("/admin/ai/config/vision")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"QWEN\",\"model\":\"qwen3.8-flash\",\"apiKey\":\"sk-test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.model").value("qwen3.8-flash"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void ordinaryUserCannotReadAiConfig() throws Exception {
        mockMvc.perform(get("/admin/ai/config"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousUserCannotReadAiUsage() throws Exception {
        mockMvc.perform(get("/admin/ai/usage"))
                .andExpect(status().isUnauthorized());
    }
}
